package com.antai.xiaozhi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 对应表 intake_task：解析任务落库，重启不丢 */
@Data
public class IntakeTask {
    private Long id;
    private String taskId;
    private String reqId;
    private Long memberId;
    private String inputType;
    private String rawText;
    private String model;
    private String status;
    private String parsedJson;
    private Long listingId;
    private LocalDateTime createdAt;
}
