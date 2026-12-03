package com.antai.xiaozhi.controller.dto;

/** 一张图里含全部房源条目 */
public record PosterRenderResult(String imageBase64, int width, int height, int count) {
}
