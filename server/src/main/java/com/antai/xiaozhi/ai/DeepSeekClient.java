package com.antai.xiaozhi.ai;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * DeepSeek 客户端（OpenAI 兼容协议）。
 *
 * 只做一件事：给 system + user 两条消息，拿回一段文本。
 * 失败最多重试 1 次，避免把额度烧在坏请求上。
 */
@Slf4j
@Component
public class DeepSeekClient {

    private final AppProperties.Ai cfg;
    private final ObjectMapper om = new ObjectMapper();
    private final HttpClient http;

    /** 构造时只读配置并建连接池；真正发请求在 chat/chatRaw。 */
    public DeepSeekClient(AppProperties props) {
        this.cfg = props.getAi();
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** 一次调用的结果：正文 + token 用量 + 实测耗时。 */
    public record Completion(String content, int promptTokens, int completionTokens, long latencyMs) {
    }

    /**
     * 调一次 DeepSeek，拿回模型的回复。
     *
     * 重试策略（这段逻辑别看简单，改之前想清楚）：
     *   最多尝试 2 次。
     *   - 401 / 402 / 429 是「你自己的问题」（key 错、没钱、被限流），重试也不会变好，
     *     所以立刻抛出，省时间也省额度；
     *   - 超时、连接失败这类「临时故障」才值得再试一次；
     *   - 两次都失败，才把最后一次的错误抛给上层。
     */
    public Completion chat(String system, String user) {
        // 没配 key 就没必要发请求，直接抛业务异常
        if (cfg.getApiKey() == null || cfg.getApiKey().isBlank()) {
            throw new BizException(ErrorCode.AI_FAILED, "未配置 DeepSeek API Key");
        }

        // 第 1 步：把 system（规则）和 user（房源文本）拼成 HTTP 请求体。
        String body = buildBody(system, user);

        // 第 2 步：记下开始时间（毫秒时间戳）。
        // 这个耗时不是 DeepSeek 返回的，是我们自己测的：后面减一下就是总耗时。
        long start = System.currentTimeMillis();

        // 为什么要把异常「存起来」而不是直接抛？
        // 因为一抛出去方法就结束了，没法再试第二次。
        // 所以第一次失败先记在 last 里，等循环结束再决定抛哪个。
        BizException last = null;

        // 第 3 步：最多试 2 次（attempt 依次是 1、2）
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                // 3.1 真正发请求：
                //     buildRequest(body) 组装 URL、请求头、超时；
                //     http.send(...) 发出去并等响应；
                //     BodyHandlers.ofString() = 把响应体当成字符串收下来。
                HttpResponse<String> resp = http.send(buildRequest(body), HttpResponse.BodyHandlers.ofString());

                // 3.2 算耗时。注意这是「从开始到现在」，
                //     如果前面失败过一次，这个数字里也包含了那次的时间。
                long cost = System.currentTimeMillis() - start;

                // 3.3 HTTP 200 = 成功。把响应字符串交给 parse() 解析成 Completion，然后返回。
                //     执行到 return，整个方法就结束了，后面的代码不再执行。
                if (resp.statusCode() == 200) {
                    return parse(resp.body(), cost);
                }

                // 3.4 不是 200：先取状态码，打一条 warn 日志（方便以后查「到底哪次失败、什么错」）。
                int code = resp.statusCode();
                log.warn("deepseek http {} on attempt {}", code, attempt);

                // 3.5 这三类错误重试无意义，立刻抛出：
                //     401 key 无效 / 402 余额不足 / 429 请求太频繁。
                //     抛出后会走下面的 catch (BizException e)，被原样再抛出。
                if (code == 401) throw new BizException(ErrorCode.AI_FAILED, "DeepSeek API Key 无效");
                if (code == 402) throw new BizException(ErrorCode.AI_FAILED, "DeepSeek 账户余额不足");
                if (code == 429) throw new BizException(ErrorCode.AI_FAILED, "DeepSeek 请求太频繁");

                // 3.6 其他状态码（500、502、503…）可能是对方临时抽风，值得再试一次。
                //     存进 last，循环继续下一轮。
                last = new BizException(ErrorCode.AI_FAILED, "DeepSeek 返回 " + code);

            } catch (BizException e) {
                // 3.5 抛出来的业务异常，别被下面的 catch(Exception) 吞掉，
                // 这里原样往上抛。所以它必须写在 catch (Exception) 前面。
                throw e;
            } catch (Exception e) {
                // 网络超时、连接被拒、DNS 解析失败都会掉进这里。
                // 记日志 → 存异常 → 交给下一次尝试。
                log.warn("deepseek call failed: {}", e.getMessage());
                last = new BizException(ErrorCode.AI_FAILED, "DeepSeek 调用超时或网络异常");
            }
        }

        // 循环走完还没 return，说明两次都失败了。
        // last 正常不会为 null，但编译器不知道，所以写个兜底，避免抛 null。
        throw last == null ? new BizException(ErrorCode.AI_FAILED, "DeepSeek 调用失败") : last;
    }

    /** 给 Agent 用：允许传入完整请求体（含 tools / messages 历史） */
    public JsonNode chatRaw(ObjectNode body) {
        if (cfg.getApiKey() == null || cfg.getApiKey().isBlank()) {
            throw new BizException(ErrorCode.AI_FAILED, "未配置 DeepSeek API Key");
        }
        try {
            HttpResponse<String> resp = http.send(buildRequest(body.toString()),
                    HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new BizException(ErrorCode.AI_FAILED, "DeepSeek 返回 " + resp.statusCode());
            }
            return om.readTree(resp.body()).path("choices").path(0).path("message");
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "DeepSeek 调用失败");
        }
    }

    /** 暴露 ObjectMapper 给 AgentService 组装 tools 请求体，避免重复创建。 */
    public ObjectMapper mapper() {
        return om;
    }

    /** 统一拼 URL/鉴权头/超时；baseUrl 末尾不要带 /。 */
    private HttpRequest buildRequest(String body) {
        return HttpRequest.newBuilder(URI.create(cfg.getBaseUrl() + "/chat/completions"))
                .timeout(Duration.ofMillis(cfg.getTimeoutMs()))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    /** 文本解析请求体：强制 json_object，temperature 0 保证同一输入结果稳定。 */
    private String buildBody(String system, String user) {
        ObjectNode root = om.createObjectNode();
        root.put("model", cfg.getModel());
        root.put("temperature", cfg.getTemperature());
        root.put("max_tokens", cfg.getMaxTokens());
        root.put("stream", false);
        root.putObject("response_format").put("type", "json_object");

        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", system);
        messages.addObject().put("role", "user").put("content", user);
        return root.toString();
    }

    /** 解析 200 响应；choices[0] 缺失或不是 JSON 时抛 AI_FAILED，不返回半截数据。 */
    private Completion parse(String body, long cost) {
        try {
            JsonNode node = om.readTree(body);
            String content = node.path("choices").path(0).path("message").path("content").asText();
            JsonNode usage = node.path("usage");
            return new Completion(content,
                    usage.path("prompt_tokens").asInt(),
                    usage.path("completion_tokens").asInt(),
                    cost);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AI_FAILED, "DeepSeek 返回无法解析");
        }
    }
}