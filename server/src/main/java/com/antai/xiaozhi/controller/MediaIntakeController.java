package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.IntakeResult;
import com.antai.xiaozhi.controller.dto.MediaImageRequest;
import com.antai.xiaozhi.service.MediaIntakeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;

/**
 * 截图/语音录入入口。
 *
 * 上游：小程序拍照、录音；
 * 下游：MediaIntakeService.fromImage/fromAudio（大小校验 → 多模态模型 → IntakeService）。
 */
@RestController
@RequestMapping("/api/intake")
@RequiredArgsConstructor
public class MediaIntakeController {

    /** base64 会膨胀约 1/3；6MB 原图对应约 8.4MB 字符串，这里先挡超大请求。 */
    private static final int MAX_IMAGE_BASE64 = 8_500_000;
    private static final long MAX_AUDIO_BYTES = 10L * 1024 * 1024;

    private final MediaIntakeService mediaIntakeService;

    /** 截图：传 base64，避免小程序要配上传域名 */
    @PostMapping("/image")
    public Result<IntakeResult> image(@RequestBody MediaImageRequest req) {
        if (req == null || req.imageBase64() == null || req.imageBase64().isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少截图");
        }
        if (req.imageBase64().length() > MAX_IMAGE_BASE64) {
            throw new BizException(ErrorCode.BAD_PARAM, "截图超过 6MB");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(req.imageBase64());
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_PARAM, "截图格式不对");
        }
        String mime = req.mime() == null || req.mime().isBlank() ? "image/jpeg" : req.mime();
        return Result.ok(mediaIntakeService.fromImage(req.reqId(), bytes, mime));
    }

    /** 语音：multipart 直传音频文件 */
    @PostMapping("/audio")
    public Result<IntakeResult> audio(@RequestParam("file") MultipartFile file,
                                      @RequestParam(value = "reqId", required = false) String reqId) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "没有收到录音");
        }
        // 在 getBytes() 之前按 Content-Length 判断，避免先把超大文件读进内存。
        if (file.getSize() > MAX_AUDIO_BYTES) {
            throw new BizException(ErrorCode.BAD_PARAM, "录音超过 10MB");
        }
        try {
            String mime = file.getContentType();
            // 小程序上传的 mp3 常被标成 octet-stream，模型会拒绝
            if (mime == null || mime.isBlank() || mime.contains("octet-stream")) {
                mime = "audio/mpeg";
            }
            return Result.ok(mediaIntakeService.fromAudio(reqId, file.getBytes(), mime));
        } catch (java.io.IOException e) {
            throw new BizException(ErrorCode.BAD_PARAM, "录音读取失败");
        }
    }
}