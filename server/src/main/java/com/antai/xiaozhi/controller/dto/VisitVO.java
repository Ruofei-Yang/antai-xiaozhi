package com.antai.xiaozhi.controller.dto;

import lombok.Data;

/** 带看记录（详情页列表用） */
@Data
public class VisitVO {
    private Long id;
    private String memberName;
    private String visitDate;
    private Integer customerCount;
    private String note;
}
