package com.antai.xiaozhi.controller.dto;

import java.math.BigDecimal;

/**
 * 解析出来的草稿（也用于人工修改后的回传）。
 * 所有字段可空：模型/规则抽不到的字段就是 null，不要去猜。
 */
public record ListingDraft(
        String crmNo,
        String dealType,
        String propertyType,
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
        BigDecimal rentPrice,
        String remark
){
}
