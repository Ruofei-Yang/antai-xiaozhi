package com.antai.xiaozhi.controller.dto;

/** 一张图里含全部房源条目 */
public record PosterRenderResult(
        // PNG 的 base64，前端拼 data:image/png;base64, 后显示/保存
        String imageBase64,
        // 实际画布尺寸（像素），海报固定 900 宽，高度随条目数变化
        int width,
        int height,
        // 本次成功画进海报的房源条数
        int count) {
}
