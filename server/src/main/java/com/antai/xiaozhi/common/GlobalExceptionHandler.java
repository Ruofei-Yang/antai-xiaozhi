package com.antai.xiaozhi.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 全局异常出口。
 *
 * 上游：所有 Controller / Service 抛出的异常；
 * 下游：统一转成 Result（code + message），前端只认这一种响应形状。
 *
 * 分三类：业务异常（预期内，warn）、参数/请求格式错误（400 类）、其余（error 堆栈）。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：code 原样返回，前端按 code 分支提示。 */
    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        // 业务异常是预期内的，只记 warn，不打堆栈
        log.warn("biz error: code={} msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** JSON 解析失败、必填参数缺失、类型不匹配等，本质都是调用方参数问题。 */
    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            IllegalArgumentException.class
    })
    public Result<Void> handleBadRequest(Exception e) {
        log.warn("bad request: {}", e.getMessage());
        return Result.fail(ErrorCode.BAD_PARAM, "请求参数格式不正确");
    }

    /** 唯一索引冲突：并发提交同一房源时兜底，提示用户刷新列表。 */
    @ExceptionHandler({DuplicateKeyException.class, DataIntegrityViolationException.class})
    public Result<Void> handleDuplicate(Exception e) {
        log.warn("duplicate or constraint violation: {}", e.getMessage());
        return Result.fail(ErrorCode.DUPLICATE, "数据已存在或关联数据无效，请刷新后重试");
    }

    /** 上传超过 spring.servlet.multipart 限制；容器可能在进 Controller 前就抛出。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        log.warn("upload too large: {}", e.getMessage());
        return Result.fail(ErrorCode.BAD_PARAM, "文件超过大小限制");
    }

    /** 兜底：未预料异常打完整堆栈，但只给前端一句模糊提示，避免泄露内部信息。 */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        log.error("unexpected error", e);
        return Result.fail(500, "服务器开小差了");
    }
}