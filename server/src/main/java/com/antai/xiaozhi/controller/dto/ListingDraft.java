package com.antai.xiaozhi.controller.dto;

import java.math.BigDecimal;

/**
 * 解析出来的草稿（也用于人工修改后的回传）。
 * 所有字段可空：模型/规则抽不到的字段就是 null，不要去猜。
 */
public record ListingDraft(
        // CRM 编号：解析不到就 null，确认页可人工补
        String crmNo,
        // 交易/物业类型；确认入库时 ListingService 会补默认值和校验
        String dealType,
        String propertyType,
        // 位置信息：这里存“小区名”而不是 communityId，入库时才查/建小区
        String district,
        String areaName,
        String communityName,
        String building,
        String unit,
        String roomNo,
        // 楼层与户型：都是原始整数，不做“9/10层”这种拼接
        Integer floor,
        Integer floorTotal,
        Integer rooms,
        Integer halls,
        Integer baths,
        Integer balconies,
        // 面积（㎡）；单价不在这里，由售价和面积现算
        BigDecimal area,
        String orientation,
        String decoration,
        String propertyNature,
        // 售价（万元）、租金（元/月）
        BigDecimal salePrice,
        BigDecimal rentPrice,
        String remark
){
}
