package com.antai.xiaozhi.controller.dto;

/** created=false 表示命中去重，existingId 指向已有房源 */
public record ListingCreateResult(boolean created, Long id, String crmNo, String message) {
}
