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
import java.util.Base64;

/**
 * 截图识别（qwen3-vl-plus）与语音转写（qwen3-asr-flash）。
 * 两者都走百炼的 OpenAI 兼容接口，用的是同一把 DASHSCOPE_API_KEY。
 */
@Slf4j
@Component
public class MediaAiClient {

    private final AppProperties.Media cfg;
    private final ObjectMapper om = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    /** 构造时读配置；连接超时固定 10s，单次请求超时用 cfg.timeoutMs。 */
    public MediaAiClient(AppProperties props) {
        this.cfg = props.getMedia();
    }

    /**
     * 语音 → 文字；失败抛 MEDIA_FAILED，由 MediaIntakeService 决定是否提示重录。
     * input_audio 同时给 data URI 和 format：只给 data 时部分模型会拒收。
     */
    public String transcribe(byte[] audio, String mime) {
        if (audio == null || audio.length == 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "语音不能为空");
        }
        String safeMime = (mime == null || mime.isBlank()) ? "audio/wav" : mime;
        String data = "data:" + safeMime + ";base64," + Base64.getEncoder().encodeToString(audio);
        ObjectNode root = baseBody(cfg.getAsrModel());
        ArrayNode messages = root.putArray("messages");
        ObjectNode msg = messages.addObject().put("role", "user");
        ArrayNode content = msg.putArray("content");
        ObjectNode part = content.addObject().put("type", "input_audio");
        part.putObject("input_audio").put("data", data).put("format", audioFormat(safeMime));
        return call(root, "语音转写");
    }

    /** 截图 → 模型输出 JSON 文本 */
    public String extractImage(byte[] image, String mime, String prompt) {
        if (image == null || image.length == 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "图片不能为空");
        }
        String data = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(image);
        ObjectNode root = baseBody(cfg.getVlModel());
        ArrayNode messages = root.putArray("messages");
        ObjectNode msg = messages.addObject().put("role", "user");
        ArrayNode content = msg.putArray("content");
        ObjectNode img = content.addObject().put("type", "image_url");
        img.putObject("image_url").put("url", data);
        content.addObject().put("type", "text").put("text", prompt);
        return call(root, "截图识别");
    }

    /** 从 MIME 推 input_audio.format；微信录音常见 wav/mp3/m4a。 */
    private String audioFormat(String mime) {
        String m = mime.toLowerCase();
        if (m.contains("mpeg") || m.contains("mp3")) return "mp3";
        if (m.contains("mp4") || m.contains("m4a")) return "mp4";
        if (m.contains("webm")) return "webm";
        if (m.contains("amr")) return "amr";
        if (m.contains("ogg")) return "ogg";
        return "wav";
    }

    /** 视觉/语音共用最小请求体：模型名 + 输出上限。 */
    private ObjectNode baseBody(String model) {
        ObjectNode root = om.createObjectNode();
        root.put("model", model);
        root.put("max_tokens", 1000);
        return root;
    }

    /** 发一次百炼请求：非 200 记状态码并抛 MEDIA_FAILED；异常统一转成用户能看懂的提示。 */
    private String call(ObjectNode body, String what) {
        if (cfg.getKey() == null || cfg.getKey().isBlank()) {
            throw new BizException(ErrorCode.MEDIA_FAILED, "未配置百炼 Key，无法" + what);
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(cfg.getBaseUrl() + "/chat/completions"))
                    .timeout(Duration.ofMillis(cfg.getTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + cfg.getKey())
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warn("media ai http {}: {}", resp.statusCode(), trim(resp.body()));
                throw new BizException(ErrorCode.MEDIA_FAILED, what + "失败（" + resp.statusCode() + "）");
            }
            JsonNode node = om.readTree(resp.body());
            return node.path("choices").path(0).path("message").path("content").asText("");
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("media ai error: {}", e.getMessage());
            throw new BizException(ErrorCode.MEDIA_FAILED, what + "超时或网络异常");
        }
    }

    /** 日志里只保留响应前 200 字，避免把整页 base64/HTML 打进日志。 */
    private String trim(String s) {
        return s == null ? "" : (s.length() > 200 ? s.substring(0, 200) : s);
    }
}