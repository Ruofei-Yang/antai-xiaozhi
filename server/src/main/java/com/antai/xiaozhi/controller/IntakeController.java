package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.IntakeRequest;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.service.IntakeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文本录入入口。
 *
 * 上游：小程序“粘贴文本”；
 * 下游：IntakeService.intake（规则+模型抽取 → 落库 → 返回 taskId）。
 */
@RestController
@RequestMapping("/api/intake")
@RequiredArgsConstructor
public class IntakeController {

    private final IntakeService intakeService;

    /**
     * 文本录入。
     * body: { "reqId": "uuid", "type": "text", "text": "..." }
     * 截图走 /api/intake/image，语音走 /api/intake/audio。
     *
     * reqId 是客户端生成的幂等键：同一个 reqId 重复提交会直接返回上次的任务。
     */
    @PostMapping
    public Result<IntakeResult> intake(@RequestBody(required = false) IntakeRequest req) {
        if (req == null) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少请求内容");
        }
        return Result.ok(intakeService.intake(req));
    }

    /** 按 taskId 回查解析结果；确认页刷新/断线重连都靠它。 */
    @GetMapping("/{taskId}")
    public Result<IntakeResult> get(@PathVariable String taskId) {
        return Result.ok(intakeService.get(taskId));
    }
}