package com.antai.xiaozhi.controller.dto;

import java.util.List;

/** 小智的一句话回复 + 命中房源 + 前端动作 + 录入任务号 */
public record AgentReply(String reply, List<Item> items, String action, String taskId) {

    /** 命中房源的卡片数据。 */
    public record Item(Long id, String title, String meta, String price) {
    }
}