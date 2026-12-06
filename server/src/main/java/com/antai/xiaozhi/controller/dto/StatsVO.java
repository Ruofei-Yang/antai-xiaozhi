package com.antai.xiaozhi.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 「我的」页顶部数字，全部来自数据库 */
@Data
@AllArgsConstructor
public class StatsVO {
    // 门店在册房源总数（团队共享，不按 created_by 过滤；deleted_at is null）
    private long total;
    // 其中状态为“公盘”的数量；首页/我的页的“在售”都用它
    private long publicCount;
    // 带看客户总人次：SUM(listing_visit.customer_count)，不是记录条数，也不是当前成员个人数据
    private long visitCount;
}
