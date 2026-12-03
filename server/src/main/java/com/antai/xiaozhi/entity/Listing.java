package com.antai.xiaozhi.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 对应表 listing。district / areaName / communityName 来自 JOIN community。 */
@Data
public class Listing {
    private Long id;
    private String crmNo;
    private String dealType;
    private String propertyType;
    private String status;
    private Long communityId;
    private String building;
    private String unit;
    private String roomNo;
    private Integer floor;
    private Integer floorTotal;
    private Integer rooms;
    private Integer halls;
    private Integer baths;
    private Integer balconies;
    private BigDecimal area;
    private String orientation;
    private String decoration;
    private String propertyNature;
    private BigDecimal salePrice;
    private BigDecimal rentPrice;
    private Integer unitPrice;
    private String remark;
    private String sourcePlatform;
    private String sourceUrl;
    private String sourceText;
    private String dedupeKey;
    private Long createdBy;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;

    // 以下字段不是表列，由查询补齐
    private String district;
    private String areaName;
    private String communityName;
    private Integer visitCount;
    private String tagNames;
}
