package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.AgentReply;
import com.antai.xiaozhi.service.AgentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 小智对话入口。
 * 上游：小程序小智组件；下游：AgentService.chat（模型选工具 → 查房源/建草稿）。
 */
@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentService agentService;

    /**
     * 一句话 + 最近几轮历史 → 结果。
     * body: { "text": "...", "history": [{"role":"user","content":"..."}, ...] }
     *
     * 上游：小程序小智组件；
     * 下游：AgentService.chat（选工具、查房源或建草稿）。
     */
    @PostMapping("/chat")
    public Result<AgentReply> chat(@RequestBody(required = false) Map<String, Object> body) {
        Object rawText = body == null ? null : body.get("text");
        if (!(rawText instanceof String text) || text.isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "说点什么吧");
        }

        // 只保留形状正确的历史项，避免前端传错类型导致 ClassCastException。
        List<Map<String, String>> history = new ArrayList<>();
        Object h = body.get("history");
        if (h instanceof List<?> list) {
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> m)) continue;
                Object role = m.get("role");
                Object content = m.get("content");
                if (role instanceof String r && content instanceof String c) {
                    history.add(Map.of("role", r, "content", c));
                }
            }
        }
        return Result.ok(agentService.chat(text, history));
    }
}