package com.antai.xiaozhi.service;

import com.antai.xiaozhi.ai.AiParser;
import com.antai.xiaozhi.ai.Extraction;
import com.antai.xiaozhi.ai.MediaAiClient;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 截图 / 语音入口。
 *
 * 上游：MediaIntakeController 收到 base64 截图或 multipart 录音；
 * 下游：MediaAiClient 调用视觉/ASR，AiParser 转草稿，IntakeService 统一落库。
 *
 * 关键点：不新造解析逻辑，只把“文本”换成另一个来源；所有结果仍由 IntakeService 收口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaIntakeService {

    private static final int MAX_IMAGE_BYTES = 6 * 1024 * 1024;
    private static final int MAX_AUDIO_BYTES = 10 * 1024 * 1024;

    private static final String IMAGE_PROMPT_TAIL =
            "这是一个房源截图。先读图里的文字，再按字段输出 JSON；"
                    + "图里没有的字段填 null，不要推测。";

    private final MediaAiClient client;
    private final AiParser aiParser;
    private final IntakeService intakeService;

    /** 截图：先卡大小，再送视觉模型，避免大图把内存和模型请求同时撑爆。 */
    public IntakeResult fromImage(String reqId, byte[] image, String mime) {
        if (image == null || image.length == 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "截图内容为空");
        }
        if (image.length > MAX_IMAGE_BYTES) {
            throw new BizException(ErrorCode.BAD_PARAM, "截图不能超过6MB，请压缩后再试");
        }
        String content = client.extractImage(image, mime, AiParser.SYSTEM_PROMPT + IMAGE_PROMPT_TAIL);
        Extraction ex = aiParser.parseJson(content);
        return intakeService.fromExtraction(reqId, ex, null, "image");
    }

    /** 语音：先卡大小，再走 ASR；转出的文字继续走统一文本管线。 */
    public IntakeResult fromAudio(String reqId, byte[] audio, String mime) {
        if (audio == null || audio.length == 0) {
            throw new BizException(ErrorCode.BAD_PARAM, "录音内容为空");
        }
        if (audio.length > MAX_AUDIO_BYTES) {
            throw new BizException(ErrorCode.BAD_PARAM, "录音不能超过10MB，请缩短后重试");
        }
        String text = client.transcribe(audio, mime);
        if (text == null || text.isBlank()) {
            throw new BizException(ErrorCode.MEDIA_FAILED, "没听清，请再说一遍或改用文字");
        }
        log.info("asr text len={}", text.length());
        return intakeService.intakeFromText(reqId, text, "audio");
    }
}