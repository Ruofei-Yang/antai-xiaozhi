package com.antai.xiaozhi.entity;

import lombok.Data;

/** 对应表 community */
@Data
public class Community {
    private Long id;
    // 行政区，如“红桥区”
    private String district;
    // 片区/商圈，如“邵公庄”
    private String area;
    // 小区标准名；录入时先按它查，查不到再新建
    private String name;
}
