package com.antai.xiaozhi.common;

import java.util.List;

/**
 * 统一分页返回。前端只认 list / total / hasMore 三个字段。
 */
public record PageResult<T>(List<T> list, long total, int page, int size, boolean hasMore) {

    /** 统一算 hasMore：当前页之前的总数小于 total 就还有下一页。 */
    public static <T> PageResult<T> of(List<T> list, long total, int page, int size) {
        boolean hasMore = (long) page * size < total;
        return new PageResult<>(list, total, page, size, hasMore);
    }
}