package com.antai.xiaozhi.controller.dto;

import java.util.List;
import java.util.Map;

/**
 * 解析结果：草稿 + 每字段置信度 + 警告 + 命中的字段名 + 去重线索。
 * engine 说明这次是谁抽的：deepseek / rule / rule-fallback / none。
 */
public record IntakeResult(
        // 服务端生成的任务号，确认入库时回传
        String taskId,
        // 客户端请求号，用于同一用户重复提交时直接回放
        String reqId,
        // done=没有警告；partial=缺字段/价格异常，需要人工补
        String status,
        // 抽出来的草稿，字段可能为 null
        ListingDraft draft,
        // 字段名 → 置信度（0~1）；规则解析时是固定分
        Map<String, Double> confidence,
        // 给确认页的提示，例如“面积缺失”“单价异常”
        List<String> warnings,
        // 本次真正识别到的字段名
        List<String> matched,
        // 查重结果：完全命中或同小区候选
        DedupeHit dedupe,
        // 链接录入时的来源 URL
        String sourceUrl,
        // deepseek / rule / rule-fallback / none
        String engine
) {
    /** 去重线索：exactId 非空表示完全命中；否则 candidates 是同小区候选。 */
    public record DedupeHit(Long exactId, String exactText, List<Candidate> candidates) {
    }

    /** 疑似重复房源，供确认页人工判断。 */
    public record Candidate(Long id, String text) {
    }
}