package com.antai.xiaozhi.controller.dto;

import java.util.List;
import java.util.Map;

/**
 * 解析结果：草稿 + 每字段置信度 + 警告 + 命中的字段名 + 去重线索。
 * engine 说明这次是谁抽的：deepseek / rule / rule-fallback / none。
 */
public record IntakeResult(
        String taskId,
        String reqId,
        String status,
        ListingDraft draft,
        Map<String, Double> confidence,
        List<String> warnings,
        List<String> matched,
        DedupeHit dedupe,
        String sourceUrl,
        String engine
) {
    /** 去重线索：exactId 非空表示完全命中；否则 candidates 是同小区候选。 */
    public record DedupeHit(Long exactId, String exactText, List<Candidate> candidates) {
    }

    /** 疑似重复房源，供确认页人工判断。 */
    public record Candidate(Long id, String text) {
    }
}