package com.antai.xiaozhi.controller.dto;

import lombok.Data;

/** 带看记录（详情页列表用） */
@Data
public class VisitVO {
    private Long id;
    // 记录人姓名，由 member 表 LEFT JOIN 补出；成员被删时可能为空
    private String memberName;
    // 带看日期字符串（yyyy-MM-dd），不是 LocalDate，直接给前端展示
    private String visitDate;
    // 这一次带看的客户数，不是累计
    private Integer customerCount;
    private String note;
}
