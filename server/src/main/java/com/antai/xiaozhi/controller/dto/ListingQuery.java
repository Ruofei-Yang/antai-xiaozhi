package com.antai.xiaozhi.controller.dto;

/**
 * 列表查询条件：keyword（小区/房号/编号模糊）、status（精确）、page/size。
 *
 * 上游：ListingController、AgentService、IntakeService 查重；
 * 下游：ListingMapper.xml 的 LIMIT offset,size。
 *
 * page 上限 10000 是为了防 (page-1)*size 溢出 int，也防恶意深翻页拖垮数据库。
 */
public record ListingQuery(String keyword, String status, int page, int size) {

    /** 统一兜默认值和上限：page≥1、size 1..50，避免深层分页拖垮数据库。 */
    public static ListingQuery of(String keyword, String status, Integer page, Integer size) {
        int p = (page == null || page < 1) ? 1 : Math.min(page, 10000);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 50);
        return new ListingQuery(
                keyword == null ? "" : keyword.trim(),
                status == null ? "" : status.trim(),
                p, s);
    }
}