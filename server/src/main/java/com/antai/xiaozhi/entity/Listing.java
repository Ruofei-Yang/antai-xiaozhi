package com.antai.xiaozhi.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 对应表 listing。district / areaName / communityName 来自 JOIN community。 */
@Data
public class Listing {
    // 数据库自增主键；新增时留空，由 MySQL 生成
    private Long id;
    // 门店 CRM 编号，用来和线下台账对应；可以为空
    private String crmNo;
    // 出售 / 出租；空值在录入时默认成“出售”
    private String dealType;
    // 住宅 / 别墅 / 公寓 / 商铺 / 写字楼
    private String propertyType;
    // 私盘 / 公盘 / 待确认 / 淘宝池 / 已售 / 暂不推荐
    private String status;
    // 指向 community.id；录入时按小区名查找或新建
    private Long communityId;
    // 楼栋、单元、房号分开存，方便按“55号 2单元 903”这类方式查重和展示
    private String building;
    private String unit;
    private String roomNo;
    // 所在楼层 / 总楼层；用两个字段而不是“9/10”字符串，便于排序和校验
    private Integer floor;
    private Integer floorTotal;
    // 几室几厅几卫几阳台；面积、户型都保持原始数值
    private Integer rooms;
    private Integer halls;
    private Integer baths;
    private Integer balconies;
    private BigDecimal area;
    // 朝向 / 装修 / 产权性质，都是字典文本，不是枚举类
    private String orientation;
    private String decoration;
    private String propertyNature;
    // 售价（万元）、租金（元/月）、单价（元/㎡）；单价由 ListingService.calcUnitPrice 计算
    private BigDecimal salePrice;
    private BigDecimal rentPrice;
    private Integer unitPrice;
    private String remark;
    // 来源追踪：从哪个平台/链接/原始文本录入，方便回溯和排查
    private String sourcePlatform;
    private String sourceUrl;
    private String sourceText;
    // 去重键，格式 community|building|unit|roomNo；同一门店内用它判重
    private String dedupeKey;
    // 创建人 / 最后修改人，存 member.id
    private Long createdBy;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    // 软删除时间；查询时过滤 deleted_at IS NULL
    private LocalDateTime deletedAt;

    // 以下字段不是表列，由查询补齐
    // 区域、片区、小区名来自 JOIN community
    private String district;
    private String areaName;
    private String communityName;
    // 带看客户累计人次，由子查询 SUM(customer_count) 补出；tag_names 是 GROUP_CONCAT 出来的逗号串
    private Integer visitCount;
    private String tagNames;
}
