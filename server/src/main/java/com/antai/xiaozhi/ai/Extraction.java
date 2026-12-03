package com.antai.xiaozhi.ai;

import com.antai.xiaozhi.controller.dto.ListingDraft;

import java.util.List;
import java.util.Map;

/**
 * 一次抽取的结果。规则引擎和大模型都产出这个结构，
 * 所以上层（IntakeService）不需要知道到底是谁抽的。
 */
public record Extraction(
        ListingDraft draft,
        Map<String, Double> confidence,
        List<String> warnings,
        List<String> matched,
        String engine
) {
}
