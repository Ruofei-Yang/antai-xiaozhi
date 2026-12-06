package com.antai.xiaozhi.controller.dto;

import java.util.List;

/** 小智的一句话回复 + 命中房源 + 前端动作 + 录入任务号 */
public record AgentReply(
        // 模型给用户的一句话回复
        String reply,
        // 命中的房源卡片（最多 6 条）
        List<Item> items,
        // 前端要执行的动作，如 intake / search；没有就是 null
        String action,
        // 触发录房时返回的任务号，前端拿它去确认页
        String taskId) {

    /** 命中房源的卡片数据。 */
    public record Item(
            Long id,
            String title,
            // 小区/户型/面积拼好的一行
            String meta,
            // 价格文本，如“118万”
            String price) {
    }
}