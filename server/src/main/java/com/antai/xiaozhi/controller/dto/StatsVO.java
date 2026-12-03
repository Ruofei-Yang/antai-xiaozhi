package com.antai.xiaozhi.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 「我的」页顶部数字，全部来自数据库 */
@Data
@AllArgsConstructor
public class StatsVO {
    private long total;
    private long publicCount;
    private long visitCount;
}
