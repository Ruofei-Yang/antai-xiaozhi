package com.antai.xiaozhi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 对应表 intake_task：解析任务落库，重启不丢 */
@Data
public class IntakeTask {
    private Long id;
    // 对外任务号（UUID），前端用 taskId 查解析结果、确认入库
    private String taskId;
    // 客户端请求号，配合 memberId 做接口幂等，防重复点击生成两条任务
    private String reqId;
    private Long memberId;
    // text=粘贴文本，audio=语音，image=截图
    private String inputType;
    // 原始输入（文本或语音转写结果），用于回看模型抽错了什么
    private String rawText;
    // 实际使用的模型名；规则解析时为 rule
    private String model;
    // PENDING / PARSED / CONFIRMED / FAILED 等任务状态
    private String status;
    // 解析出的 ListingDraft 序列化结果；字段可能全是 null
    private String parsedJson;
    // 确认入库后回填的 listing.id；未确认时为空
    private Long listingId;
    private LocalDateTime createdAt;
}
