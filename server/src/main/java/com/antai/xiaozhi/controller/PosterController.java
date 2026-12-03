package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.PosterBatchRequest;
import com.antai.xiaozhi.controller.dto.PosterBatchResult;
import com.antai.xiaozhi.service.PosterService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 海报批量参数入口（兼容旧前端）。
 * 上游：小程序；下游：PosterService.batch。真正的图片由 PosterRenderController 直出。
 */
@RestController
@RequestMapping("/api/posters")
@RequiredArgsConstructor
public class PosterController {

    private final PosterService posterService;

    /**
     * 批量：一次最多 12 条，返回文案 + 渲染参数。
     *
     * 上游：小程序（当前未调用，保留兼容）；
     * 下游：PosterService.batch。底图固定 null，海报改由 /api/posters/render 直出。
     */
    @PostMapping("/batch")
    public Result<PosterBatchResult> batch(@RequestBody PosterBatchRequest req) {
        return Result.ok(posterService.batch(req));
    }
}