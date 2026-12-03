package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.common.UserContext;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.controller.dto.LinkRequest;
import com.antai.xiaozhi.service.LinkParseService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 链接录入入口。
 *
 * 上游：小程序“粘贴链接”；
 * 下游：LinkParseService.parse（限流 → 抓取 → 转文本 → IntakeService）。
 */
@RestController
@RequestMapping("/api/intake/link")
@RequiredArgsConstructor
public class LinkIntakeController {

    private final LinkParseService linkParseService;

    /** URL 长度上限：正常分享链接远小于它，超长多半是异常输入。 */
    private static final int MAX_URL = 2048;

    /**
     * 一次只解析一个链接。
     * 解析结果和文本入口结构完全一致，确认后走同一个 POST /api/listings。
     */
    @PostMapping
    public Result<IntakeResult> parse(@RequestBody(required = false) LinkRequest req) {
        if (req == null || req.url() == null || req.url().isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少链接");
        }
        String url = req.url().trim();
        // 超长 URL 既占内存也没有正常用途，入口先挡掉。
        if (url.length() > MAX_URL) {
            throw new BizException(ErrorCode.BAD_PARAM, "链接过长");
        }
        return Result.ok(linkParseService.parse(UserContext.requireMemberId(), req.reqId(), url));
    }
}