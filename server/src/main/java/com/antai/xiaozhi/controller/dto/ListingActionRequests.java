package com.antai.xiaozhi.controller.dto;

/** 详情页三个写操作的小请求体 */
public final class ListingActionRequests {

    /** 改状态请求体。 */
    public record Status(String status) {
    }

    /** 记带看请求体。 */
    public record Visit(Integer count, String note) {
    }

    /** 写评价请求体。 */
    public record Comment(String content) {
    }

    /** 只做 record 的命名空间，禁止实例化。 */
    private ListingActionRequests() {
    }
}