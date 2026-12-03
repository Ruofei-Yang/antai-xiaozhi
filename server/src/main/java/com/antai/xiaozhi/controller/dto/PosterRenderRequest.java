package com.antai.xiaozhi.controller.dto;

import java.util.List;

/**
 * 海报直出请求（POST /api/posters/render）。
 *
 * @param listingIds 选中的房源 id；服务端去重，最多 12 条
 */
public record PosterRenderRequest(List<Long> listingIds) {
}
