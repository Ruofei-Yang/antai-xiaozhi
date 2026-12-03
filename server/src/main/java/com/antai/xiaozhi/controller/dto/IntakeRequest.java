package com.antai.xiaozhi.controller.dto;

/**
 * 文本录入入口。
 * 截图走 POST /api/intake/image，语音走 POST /api/intake/audio，
 * 所以这里只需要文本，不承载图片/音频。
 */
public record IntakeRequest(String reqId, String type, String text) {
}
