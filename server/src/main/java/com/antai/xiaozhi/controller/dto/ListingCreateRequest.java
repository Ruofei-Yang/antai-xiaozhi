package com.antai.xiaozhi.controller.dto;

import java.util.List;

/** 确认入库：taskId 用于审计，draft 是人工修正后的字段 */
public record ListingCreateRequest(
        String reqId,
        String taskId,
        ListingDraft draft,
        List<String> tags
) {
}
