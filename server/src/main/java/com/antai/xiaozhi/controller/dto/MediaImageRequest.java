package com.antai.xiaozhi.controller.dto;

/**
 * 截图录房请求（POST /api/intake/image）。
 *
 * @param reqId       客户端幂等 id，重复提交直接返回上次解析结果
 * @param imageBase64 图片 base64，不含 data URI 前缀
 * @param mime        图片 MIME，如 image/jpeg
 */
public record MediaImageRequest(String reqId, String imageBase64, String mime) {
}
