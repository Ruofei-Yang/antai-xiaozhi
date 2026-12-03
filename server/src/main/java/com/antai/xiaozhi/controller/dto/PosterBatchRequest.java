package com.antai.xiaozhi.controller.dto;

import java.util.List;

/**
 * 批量海报数据请求（POST /api/posters/batch，前端当前未调用）。
 * 上游：PosterController；下游：PosterService.batch。
 */
public record PosterBatchRequest(String reqId, List<Long> listingIds,
                                 List<String> styles, String templateId) {
}
