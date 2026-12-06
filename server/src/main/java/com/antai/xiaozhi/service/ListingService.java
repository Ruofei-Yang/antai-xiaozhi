package com.antai.xiaozhi.service;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.BoundedCache;
import com.antai.xiaozhi.common.DuplicateListingException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.ListingKey;
import com.antai.xiaozhi.common.PageResult;
import com.antai.xiaozhi.common.Texts;
import com.antai.xiaozhi.common.UserContext;
import com.antai.xiaozhi.controller.dto.CommentVO;
import com.antai.xiaozhi.controller.dto.ListingCreateRequest;
import com.antai.xiaozhi.controller.dto.ListingCreateResult;
import com.antai.xiaozhi.controller.dto.ListingDraft;
import com.antai.xiaozhi.controller.dto.ListingQuery;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.StatsVO;
import com.antai.xiaozhi.controller.dto.VisitVO;
import com.antai.xiaozhi.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 房源服务：读走分页查询，写入库前统一做字段清洗与边界校验。
 *
 * 上游：ListingController、AgentService（只读查询）；
 * 下游：ListingRepository 落 MySQL，IntakeService 确认解析任务。
 *
 * 写入是“解析草稿 → 人工确认 → 正式房源”的最后一步：
 * 这里必须把模型/人工可能带进来的超长文本、负数、越界楼层全部挡掉。
 */
@Service
@RequiredArgsConstructor
public class ListingService {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 全应用唯一一套状态词表，数据库里存的就是这些值。 */
    public static final Set<String> STATUSES =
            Set.of("私盘", "公盘", "待确认", "淘宝池", "已售", "暂不推荐");

    private static final Set<String> DEAL_TYPES = Set.of("出售", "出租");
    private static final Set<String> PROPERTY_TYPES =
            Set.of("住宅", "别墅", "公寓", "商铺", "写字楼");

    private final ListingRepository repository;
    private final IntakeService intakeService;

    /**
     * 入库幂等缓存：只防“同一用户同一 reqId 双击”，不是数据源。
     * 上限 500 条；真正的唯一约束仍在 MySQL 的 crm_no / dedupe_key。
     */
    private final BoundedCache<String, ListingCreateResult> reqIndex = new BoundedCache<>(500);

    // ---------------- 读 ----------------

    /** 列表：repository 负责 SQL 分页，这里只校验查询对象。 */
    public PageResult<ListingVO> list(ListingQuery q) {
        if (q == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "查询条件不能为空");
        }
        List<ListingVO> rows = repository.findPage(q);
        long total = repository.count(q);
        return PageResult.of(rows, total, q.page(), q.size());
    }

    /** 首页统计：三次 count/聚合查询，都是小表索引扫描。 */
    public StatsVO stats() {
        // 团队共享口径：没有按 member 过滤，统计的是整店的房源/公盘/带看
        long total = repository.count(new ListingQuery("", "", 1, 1));
        long publicCount = repository.count(new ListingQuery("", "公盘", 1, 1));
        return new StatsVO(total, publicCount, repository.totalVisits());
    }

    /** 带看历史：先确认房源存在，再查 listing_visit。 */
    public List<VisitVO> listVisits(Long id) {
        detail(id);
        return repository.findVisits(id);
    }

    /** 评论历史：先确认房源存在，再查 listing_review。 */
    public List<CommentVO> listComments(Long id) {
        detail(id);
        return repository.findComments(id);
    }

    /** 详情：不存在统一转成业务异常，避免 Controller 处理 null。 */
    public ListingVO detail(Long id) {
        requireId(id);
        return repository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.BAD_PARAM, "房源不存在"));
    }

    // ---------------- 写 ----------------

    /**
     * 确认入库。
     * 事务边界：房源、标签、社区、intake_task 确认要么一起成功，要么一起回滚。
     */
    @Transactional
    public ListingCreateResult create(ListingCreateRequest req) {
        if (req == null || req.draft() == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少房源字段");
        }
        Long memberId = UserContext.requireMemberId();
        String reqId = Texts.optional(req.reqId(), 64, "请求 id");
        String taskId = Texts.require(req.taskId(), 64, "解析任务 id");

        // 幂等键必须带 memberId：不同经纪人可能碰巧用同一个 reqId
        String cacheKey = memberId + "|" + reqId;
        if (reqId != null) {
            ListingCreateResult done = reqIndex.get(cacheKey);
            if (done != null) {
                return done;
            }
        }

        // 先确认任务属于当前用户且存在；不存在会抛 BAD_PARAM。
        // 下一步：normalizeDraft 清洗字段 → repository.save 落库 → intakeService.confirm 改任务状态。
        intakeService.get(taskId);

        ListingDraft d = normalizeDraft(req.draft());
        List<String> tags = normalizeTags(req.tags());

        // 第一层查重：门店 CRM 编号（线下台账编号）不能重复
        Optional<ListingVO> byCrm = d.crmNo() == null
                ? Optional.empty() : repository.findByCrmNo(d.crmNo());
        if (byCrm.isPresent()) {
            throw new DuplicateListingException("房源编号已存在", byCrm.get().id(), d.crmNo());
        }

        // 第二层查重：小区+楼栋+单元+房号；缺房号时返回 null，跳过这一层
        String key = ListingKey.of(d.communityName(), d.building(), d.unit(), d.roomNo());
        if (key != null) {
            Optional<ListingVO> byKey = repository.findByDedupeKey(key);
            if (byKey.isPresent()) {
                throw new DuplicateListingException("同小区同房号已存在", byKey.get().id(), byKey.get().crmNo());
            }
        }

        // 单价不信任前端：统一由售价（万元）和面积现算，避免展示价和单价对不上
        Integer unitPrice = calcUnitPrice(d.salePrice(), d.area());
        // 新录入的房源强制从“待确认”开始，不能由客户端直接指定成“公盘”
        ListingVO vo = new ListingVO(
                null, d.crmNo(), d.dealType(), d.propertyType(), "待确认",
                d.district(), d.areaName(), d.communityName(),
                d.building(), d.unit(), d.roomNo(),
                d.floor(), d.floorTotal(), d.rooms(), d.halls(), d.baths(), d.balconies(),
                d.area(), d.orientation(), d.decoration(), d.propertyNature(),
                d.salePrice(), unitPrice, d.rentPrice(), d.remark(),
                0, tags, LocalDateTime.now().format(TS));

        ListingVO saved = repository.save(vo, memberId);
        intakeService.confirm(taskId, saved.id());

        ListingCreateResult result = new ListingCreateResult(true, saved.id(), saved.crmNo(), "已入库");
        if (reqId != null) {
            reqIndex.put(cacheKey, result);
        }
        return result;
    }

    /** 改状态：先查存在，再按白名单更新；返回更新后的详情给前端直接替换卡片。 */
    public ListingVO updateStatus(Long id, String status) {
        requireId(id);
        if (status == null || !STATUSES.contains(status)) {
            throw new BizException(ErrorCode.BAD_PARAM, "状态不合法");
        }
        detail(id);
        repository.updateStatus(id, status, UserContext.requireMemberId());
        return detail(id);
    }

    /** 带看记录：1~99 人，备注最多 200 字。 */
    public void addVisit(Long id, Integer count, String note) {
        requireId(id);
        int c = count == null ? 1 : count;
        if (c < 1 || c > 99) {
            throw new BizException(ErrorCode.BAD_PARAM, "带看客户数请填 1~99");
        }
        String safeNote = Texts.optional(note, 200, "带看备注");
        detail(id);
        repository.addVisit(id, UserContext.requireMemberId(), c, safeNote);
    }

    /** 评价：最多 500 字，避免长文本拖慢列表接口。 */
    public void addComment(Long id, String content) {
        requireId(id);
        String safe = Texts.require(content, 500, "评价内容");
        detail(id);
        repository.addComment(id, UserContext.requireMemberId(), safe);
    }

    /** 软删除：保留历史，同时让 crm_no/dedupe_key 的唯一索引失效（见 schema 生成列）。 */
    public void delete(Long id) {
        requireId(id);
        detail(id);
        repository.delete(id, UserContext.requireMemberId());
    }

    // ---------------- 字段清洗 ----------------

    /**
     * 把前端/模型回传的草稿收敛成可入库的值。
     * 原则：能默认的默认，越界的直接报错，不替用户猜。
     */
    private ListingDraft normalizeDraft(ListingDraft d) {
        String dealType = Texts.optional(d.dealType(), 8, "交易类型");
        if (dealType == null) {
            dealType = "出售";
        } else if (!DEAL_TYPES.contains(dealType)) {
            throw new BizException(ErrorCode.BAD_PARAM, "交易类型只能是出售或出租");
        }

        String propertyType = Texts.optional(d.propertyType(), 8, "物业类型");
        if (propertyType == null) {
            propertyType = "住宅";
        } else if (!PROPERTY_TYPES.contains(propertyType)) {
            throw new BizException(ErrorCode.BAD_PARAM, "物业类型不在允许范围");
        }

        String community = Texts.require(d.communityName(), 60, "小区名");
        String crmNo = Texts.optional(d.crmNo(), 32, "房源编号");
        BigDecimal area = range(d.area(), "面积", new BigDecimal("0.01"), new BigDecimal("10000"));
        BigDecimal salePrice = range(d.salePrice(), "售价", new BigDecimal("0.01"), new BigDecimal("100000"));
        BigDecimal rentPrice = range(d.rentPrice(), "租金", new BigDecimal("0.01"), new BigDecimal("1000000"));
        if (salePrice == null && rentPrice == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "售价或租价至少填一个");
        }

        Integer floor = rangeInt(d.floor(), "所在楼层", 1, 200);
        Integer floorTotal = rangeInt(d.floorTotal(), "总层数", 1, 200);
        if (floor != null && floorTotal != null && floor > floorTotal) {
            throw new BizException(ErrorCode.BAD_PARAM, "楼层不能大于总层数");
        }

        return new ListingDraft(
                crmNo, dealType, propertyType,
                Texts.optional(d.district(), 30, "区域"),
                Texts.optional(d.areaName(), 30, "片区"),
                community,
                Texts.optional(d.building(), 30, "座栋"),
                Texts.optional(d.unit(), 30, "单元"),
                Texts.optional(d.roomNo(), 30, "房号"),
                floor, floorTotal,
                rangeInt(d.rooms(), "室", 0, 20),
                rangeInt(d.halls(), "厅", 0, 20),
                rangeInt(d.baths(), "卫", 0, 20),
                rangeInt(d.balconies(), "阳台", 0, 20),
                area,
                Texts.optional(d.orientation(), 20, "朝向"),
                Texts.optional(d.decoration(), 20, "装修"),
                Texts.optional(d.propertyNature(), 30, "产权性质"),
                salePrice, rentPrice,
                Texts.optional(d.remark(), 500, "备注"));
    }

    /** 标签去重、去空、限数量与单标签长度。 */
    private List<String> normalizeTags(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        // LinkedHashSet 既去重又保留录入顺序，前端标签顺序不会乱
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String tag : raw) {
            String safe = Texts.optional(tag, 12, "标签");
            if (safe != null) {
                unique.add(safe);
            }
            // 一只房源最多 10 个标签，防止列表/海报被标签撑爆
            if (unique.size() >= 10) {
                break;
            }
        }
        return new ArrayList<>(unique);
    }

    /** 售价（万元）×10000 ÷ 面积，四舍五入到元；无售价/面积时返回 null。 */
    private Integer calcUnitPrice(BigDecimal salePrice, BigDecimal area) {
        if (salePrice == null || area == null || area.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        BigDecimal unit = salePrice.multiply(new BigDecimal("10000"))
                .divide(area, 0, RoundingMode.HALF_UP);
        if (unit.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "售价与面积算出的单价过大，请核对");
        }
        return unit.intValue();
    }

    /** 小数边界校验：null 放行（表示没填），越界直接报错。 */
    private BigDecimal range(BigDecimal value, String field, BigDecimal min, BigDecimal max) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new BizException(ErrorCode.BAD_PARAM, field + "超出合理范围");
        }
        // 不要 stripTrailingZeros：BigDecimal 去掉末尾 0 后可能变成科学计数法（1E+2），
        // 前端拿到的是字符串 "1E+2" 而不是 100。
        return value;
    }

    /** 整数边界校验：null 放行，越界直接报错。 */
    private Integer rangeInt(Integer value, String field, int min, int max) {
        if (value == null) {
            return null;
        }
        if (value < min || value > max) {
            throw new BizException(ErrorCode.BAD_PARAM, field + "超出合理范围");
        }
        return value;
    }

    /** 所有按 id 操作的统一入口校验，避免把 0/负数带进 SQL。 */
    private void requireId(Long id) {
        if (id == null || id <= 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "房源 id 不合法");
        }
    }
}