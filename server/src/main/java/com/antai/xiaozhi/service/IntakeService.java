package com.antai.xiaozhi.service;

import com.antai.xiaozhi.ai.Extraction;
import com.antai.xiaozhi.ai.HybridExtractor;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.ListingKey;
import com.antai.xiaozhi.common.Texts;
import com.antai.xiaozhi.common.UserContext;
import com.antai.xiaozhi.controller.dto.IntakeRequest;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.controller.dto.ListingDraft;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.entity.IntakeTask;
import com.antai.xiaozhi.mapper.IntakeTaskMapper;
import com.antai.xiaozhi.repository.ListingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * 录入解析总入口：文本 / 截图 / 链接 / 语音最终都收敛到这条管线。
 *
 * 上游：IntakeController、LinkParseService、MediaIntakeService、AgentService；
 * 下游：HybridExtractor 抽取 → ListingRepository 查重线索 → IntakeTaskMapper 落任务。
 *
 * 管线只做四件事：校验原文 → 按 reqId 查缓存 → 抽取/补来源 → 一次性持久化。
 * 注意：来源补全（链接平台、电话、发布日期）必须在 persist 之前完成，
 * 否则 GET /api/intake/{taskId} 读到的 parsed_json 会缺字段。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntakeService {

    private static final int MAX_TEXT_CHARS = 5000;
    private static final int MAX_REQ_ID_CHARS = 64;
    private static final int MAX_INPUT_TYPE_CHARS = 16;
    private static final int MAX_URL_CHARS = 2048;

    private final HybridExtractor extractor;
    private final ListingRepository listingRepository;
    private final IntakeTaskMapper taskMapper;
    private final ObjectMapper objectMapper;

    /** 文本录入入口：POST /api/intake 的唯一业务落点。 */
    public IntakeResult intake(IntakeRequest req) {
        if (req == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "请求体不能为空");
        }
        String text = Texts.require(req.text(), MAX_TEXT_CHARS, "房源文本");
        String reqId = normalizeReqId(req.reqId());
        String type = Texts.optional(req.type(), MAX_INPUT_TYPE_CHARS, "录入类型");
        return intakeFromText(reqId, text, type == null ? "text" : type);
    }

    /**
     * 语音 / Agent 等“已有文字”的入口。
     * 四参重载不补来源；链接入口用五参重载，把 enrich 放到持久化之前。
     */
    public IntakeResult intakeFromText(String reqId, String text, String inputType) {
        return intakeFromText(reqId, text, null, inputType, null);
    }

    /**
     * 统一抽取并落库：所有文本入口最终都走这里。
     * 顺序不能变——先查幂等缓存，再调用模型，最后 transform（补来源）并 persist。
     *
     * @param transform 在写 parsed_json 前对结果做一次加工；链接入口用它补平台/电话/日期
     */
    public IntakeResult intakeFromText(String reqId, String text, String sourceUrl, String inputType,
                                       UnaryOperator<IntakeResult> transform) {
        String safeReqId = normalizeReqId(reqId);
        String safeText = Texts.require(text, MAX_TEXT_CHARS, "解析文本");
        String safeType = Texts.optional(inputType, MAX_INPUT_TYPE_CHARS, "录入类型");
        String safeUrl = Texts.optional(sourceUrl, MAX_URL_CHARS, "来源链接");

        IntakeResult cached = cached(safeReqId);
        if (cached != null) {
            return cached;
        }

        Extraction ex = extractor.extract(safeText);
        //上面extract方法一路执行，给返回了一个 ai结果相关的Extraction，不过还差一些ai之外的参数，再一并返回给前端
        IntakeResult result = toResult(safeReqId, ex, safeUrl);

        //？？？transform什么东西，从一开始传进来我就不知道它在干什么
        if (transform != null) {
            result = transform.apply(result);
        }
        //复杂死了。。
        return persist(result, safeText, safeType == null ? "text" : safeType);
    }

    /** 截图链路：视觉模型已经给出 JSON，不再走规则/文本模型。 */
    public IntakeResult fromExtraction(String reqId, Extraction ex, String sourceUrl, String inputType) {
        if (ex == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "截图识别结果不能为空");
        }
        String safeReqId = normalizeReqId(reqId);
        IntakeResult cached = cached(safeReqId);
        if (cached != null) {
            return cached;
        }
        String safeUrl = Texts.optional(sourceUrl, MAX_URL_CHARS, "来源链接");
        String safeType = Texts.optional(inputType, MAX_INPUT_TYPE_CHARS, "录入类型");
        IntakeResult result = toResult(safeReqId, ex, safeUrl);
        return persist(result, null, safeType == null ? "image" : safeType);
    }

    /** 前端轮询任务：按 taskId 取回 parsed_json。 */
    public IntakeResult get(String taskId) {
        String safeTaskId = Texts.require(taskId, 64, "任务 id");
        IntakeTask task = taskMapper.findByTaskId(safeTaskId, UserContext.getMemberId());
        if (task == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "解析任务不存在");
        }
        return read(task);
    }

    /**
     * 房源入库成功后，把任务标记为已确认；与 create 共用事务。
     * 更新 0 行说明任务已被别的请求确认（或不属于当前成员），
     * 这里必须抛异常让 create 的事务回滚，否则同一份解析会被重复入库。
     */
    public void confirm(String taskId, Long listingId) {
        int rows = taskMapper.markConfirmed(taskId, listingId, UserContext.getMemberId());
        if (rows == 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "该解析任务已确认或不存在，请重新录入");
        }
    }

    /**
     * 幂等读：同一成员 + reqId 已有任务就直接回放，避免重复调模型。
     * reqId 由客户端生成，必须按 member 隔离，否则 A 用户能读到 B 用户的任务。
     */
    private IntakeResult cached(String reqId) {
        Long memberId = UserContext.getMemberId();
        if (reqId == null || memberId == null) {
            return null;
        }
        IntakeTask task = taskMapper.findByReqId(reqId, memberId);
        return task == null ? null : read(task);
    }

    /** 反序列化 parsed_json；损坏时提示重新解析，不把坏数据继续往下传。 */
    private IntakeResult read(IntakeTask task) {
        if (task.getParsedJson() == null || task.getParsedJson().isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "解析结果为空，请重新解析");
        }
        try {
            return objectMapper.readValue(task.getParsedJson(), IntakeResult.class);
        } catch (Exception e) {
            log.error("parse intake_task.parsed_json failed, taskId={}", task.getTaskId(), e);
            throw new BizException(ErrorCode.BAD_PARAM, "解析结果已损坏，请重新解析");
        }
    }

    /** 把抽取器输出转成前端协议，并计算 dedupe 线索。 */
    private IntakeResult toResult(String reqId, Extraction ex, String sourceUrl) {
        List<String> warnings = new ArrayList<>(ex.warnings() == null ? List.of() : ex.warnings());
        String status = warnings.isEmpty() ? "done" : "partial";
        String taskId = "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return new IntakeResult(taskId, reqId, status, ex.draft(), ex.confidence(), warnings,
                ex.matched(), lookupDedupe(ex.draft()), sourceUrl, ex.engine());
    }

    /** 一次性写 intake_task，保证 GET 读到的就是最终结果。 */
    private IntakeResult persist(IntakeResult result, String rawText, String inputType) {
        // 补全来源后 warnings 可能变化，状态以最终 warnings 为准。
        String status = result.warnings() == null || result.warnings().isEmpty() ? "done" : "partial";
        // 只有状态一致才复用原对象；否则用最终状态重建，避免 parsed_json 里仍是旧 status。
        IntakeResult finalResult = status.equals(result.status())
                ? result
                : new IntakeResult(result.taskId(), result.reqId(), status, result.draft(),
                result.confidence(), result.warnings(), result.matched(), result.dedupe(),
                result.sourceUrl(), result.engine());

        IntakeTask task = new IntakeTask();
        task.setTaskId(finalResult.taskId());
        task.setReqId(finalResult.reqId());
        task.setMemberId(UserContext.getMemberId());
        task.setInputType(inputType);
        task.setRawText(Texts.cap(rawText, MAX_TEXT_CHARS));
        task.setModel(finalResult.engine());
        task.setStatus(status);
        try {
            task.setParsedJson(objectMapper.writeValueAsString(finalResult));
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_PARAM, "解析结果序列化失败");
        }
        taskMapper.insert(task);
        return finalResult;
    }

    /**
     * 查重线索：先按 dedupe_key 精确命中，再找同小区候选给前端确认。
     * 候选最多 3 条，避免把整个小区都塞回前端。
     */
    private IntakeResult.DedupeHit lookupDedupe(ListingDraft d) {
        if (d == null || d.communityName() == null || d.communityName().isBlank()) {
            return new IntakeResult.DedupeHit(null, null, List.of());
        }
        String key = ListingKey.of(d.communityName(), d.building(), d.unit(), d.roomNo());
        if (key != null) {
            var exact = listingRepository.findByDedupeKey(key);
            if (exact.isPresent()) {
                ListingVO v = exact.get();
                return new IntakeResult.DedupeHit(v.id(), label(v), List.of());
            }
        }
        List<IntakeResult.Candidate> candidates = new ArrayList<>();
        for (ListingVO v : listingRepository.findPage(
                com.antai.xiaozhi.controller.dto.ListingQuery.of(d.communityName(), "", 1, 10))) {
            if (!d.communityName().equals(v.communityName())) {
                continue;
            }
            if (equal(d.roomNo(), v.roomNo())) {
                continue;
            }
            candidates.add(new IntakeResult.Candidate(v.id(), label(v)));
            if (candidates.size() >= 3) {
                break;
            }
        }
        return new IntakeResult.DedupeHit(null, null, candidates);
    }

    /** 房号比较：null 不参与相等判断，避免把“没填房号”当成同一套。 */
    private boolean equal(String a, String b) {
        return a != null && a.equals(b);
    }

    /** 给前端确认弹窗的房源短标签：小区 + 座栋 + 单元 + 房号。 */
    private String label(ListingVO v) {
        StringBuilder sb = new StringBuilder();
        sb.append(v.communityName() == null ? "" : v.communityName());
        if (v.building() != null && !v.building().isBlank()) {
            sb.append(" ").append(v.building());
        }
        if (v.unit() != null && !v.unit().isBlank()) {
            sb.append(" ").append(v.unit());
        }
        if (v.roomNo() != null && !v.roomNo().isBlank()) {
            sb.append(" ").append(v.roomNo());
        }
        return sb.toString().trim();
    }

    /** reqId 统一裁剪/限长；空串按 null 处理。 */
    private String normalizeReqId(String reqId) {
        return Texts.optional(reqId, MAX_REQ_ID_CHARS, "请求 id");
    }
}