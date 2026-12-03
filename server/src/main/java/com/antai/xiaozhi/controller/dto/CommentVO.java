package com.antai.xiaozhi.controller.dto;

import lombok.Data;

/** 评价 / 客户反馈（详情页列表用） */
@Data
public class CommentVO {
    private Long id;
    private String memberName;
    private String type;
    private String content;
    private String createdAt;
}
