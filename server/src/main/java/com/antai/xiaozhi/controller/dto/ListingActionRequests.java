package com.antai.xiaozhi.controller.dto;

/** 详情页三个写操作的小请求体 */
public final class ListingActionRequests {

    /** 改状态请求体。 */
    public record Status(String status) {
    }

    /** 记带看请求体。 */
    public record Visit(
            // 本次新增的客户数，会累加到 listing 的带看统计
            Integer count,
            // 可选备注
            String note) {
    }

    /** 写评价请求体。 */
    public record Comment(String content) {
    }

    /** 只做 record 的命名空间，禁止实例化。 */
    private ListingActionRequests() {
    }
}