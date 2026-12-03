package com.antai.xiaozhi.controller.dto;

import java.util.List;

/**
 * 文案生成请求（POST /api/copywriting）。
 * 上游：CopywritingController；下游：CopywritingService.generate。
 *
 * @param listingIds 房源 id，服务端会去重保序
 * @param styles     文风白名单，空则默认四种全生成
 */
public record CopywritingRequest(List<Long> listingIds, List<String> styles) {
}
