package com.antai.xiaozhi.controller.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 房源列表项 / 详情：字段与 CRM 房源列表一一对应。
 * 返回原始数值，拼「9/10 层」「3室2厅1卫」是前端的事。
 */
public record ListingVO(
        // 基础标识
        Long id,
        String crmNo,
        // 交易与状态
        String dealType,
        String propertyType,
        String status,
        // 位置：区/片区/小区，楼栋/单元/房号
        String district,
        String areaName,
        String communityName,
        String building,
        String unit,
        String roomNo,
        // 物理属性：楼层、户型、面积、朝向、装修、产权
        Integer floor,
        Integer floorTotal,
        Integer rooms,
        Integer halls,
        Integer baths,
        Integer balconies,
        BigDecimal area,
        String orientation,
        String decoration,
        String propertyNature,
        // 价格：售价（万元）、单价（元/㎡，服务端算好）、租金（元/月）
        BigDecimal salePrice,
        Integer unitPrice,
        BigDecimal rentPrice,
        String remark,
        // 附加展示：带看客户累计人次（SUM customer_count）、标签数组、格式化后的更新时间
        int visitCount,
        List<String> tagNames,
        String updatedAt
) {
}
