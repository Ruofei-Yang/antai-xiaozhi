package com.antai.xiaozhi.controller.dto;

import com.antai.xiaozhi.ai.StyleCopy;

import java.util.List;
import java.util.Map;

/**
 * 批量海报响应：每套房源一条，失败不影响其他条目。
 *
 * @param templateId    前端海报模板 id
 * @param backgroundUrl 固定 null：服务端已改为直出 PNG，不再生成 AI 底图
 * @param items         逐条状态、文案、渲染字段
 */
public record PosterBatchResult(String templateId, String backgroundUrl, List<Item> items) {

    /**
     * 单套房源结果。
     *
     * @param status ok / failed
     * @param copy   文风 → 文案；失败时可能为 null
     * @param render 海报用的位置/面积/价格文本
     * @param error  失败原因
     */
    public record Item(Long listingId, String status, Map<String, StyleCopy> copy,
                       Map<String, Object> render, String error) {
    }
}
