package com.antai.xiaozhi.controller.dto;

import lombok.Data;

/** 评价 / 客户反馈（详情页列表用） */
@Data
public class CommentVO {
    private Long id;
    // 写评价的人，由 member 表 LEFT JOIN 补出；成员被删时可能为空
    private String memberName;
    // 类型文本（带看反馈/房源评价），由前端决定展示样式
    private String type;
    private String content;
    // 格式化后的 yyyy-MM-dd HH:mm，直接展示
    private String createdAt;
}
