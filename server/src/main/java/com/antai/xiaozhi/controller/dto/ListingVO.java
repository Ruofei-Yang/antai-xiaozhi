package com.antai.xiaozhi.controller.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 房源列表项 / 详情：字段与 CRM 房源列表一一对应。
 * 返回原始数值，拼「9/10 层」「3室2厅1卫」是前端的事。
 */
public record ListingVO(
        Long id,
        String crmNo,
        String dealType,
        String propertyType,
        String status,
        String district,
        String areaName,
        String communityName,
        String building,
        String unit,
        String roomNo,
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
        BigDecimal salePrice,
        Integer unitPrice,
        BigDecimal rentPrice,
        String remark,
        int visitCount,
        List<String> tagNames,
        String updatedAt
) {
}
