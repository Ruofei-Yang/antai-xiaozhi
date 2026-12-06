package com.antai.xiaozhi.controller.dto;

import java.util.List;

/** 确认入库：taskId 用于审计，draft 是人工修正后的字段 */
public record ListingCreateRequest(
        // 客户端幂等号：同一 reqId 重复确认只会生成一条房源
        String reqId,
        // 解析任务号：入库前会校验任务存在，并回填 intake_task.listing_id
        String taskId,
        // 人工修正后的最终字段
        ListingDraft draft,
        // 标签文本；入库时去重、过滤空串，再绑定到房源
        List<String> tags
) {
}
