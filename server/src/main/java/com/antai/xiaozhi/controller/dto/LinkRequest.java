package com.antai.xiaozhi.controller.dto;

/** 一次一个链接，不批量 */
public record LinkRequest(String reqId, String url) {
}
