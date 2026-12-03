package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.ai.StyleCopy;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.CopywritingRequest;
import com.antai.xiaozhi.service.CopywritingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 文案生成入口。
 * 上游：小程序创作页；下游：CopywritingService.generate（缓存 → 一次 DeepSeek 批量出稿）。
 */
@RestController
@RequestMapping("/api/copywriting")
@RequiredArgsConstructor
public class CopywritingController {

    private static final int MAX_ITEMS = 12;

    private final CopywritingService service;

    /** 一次最多 12 条房源，一次模型调用出全部文案 */
    @PostMapping
    public Result<Map<Long, Map<String, StyleCopy>>> generate(@RequestBody CopywritingRequest req) {
        if (req == null || req.listingIds() == null || req.listingIds().isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        if (req.listingIds().size() > MAX_ITEMS) {
            throw new BizException(ErrorCode.BAD_PARAM, "一次最多 " + MAX_ITEMS + " 条");
        }
        return Result.ok(service.generate(req.listingIds(), req.styles()));
    }
}