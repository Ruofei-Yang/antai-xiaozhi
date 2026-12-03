package com.antai.xiaozhi.common;

/**
 * 业务异常：能预判的失败（未绑定、未登录、参数不对）都抛它，
 * 由 GlobalExceptionHandler 统一转成 Result。
 */
public class BizException extends RuntimeException {

    private final int code;

    /** code 用 ErrorCode 常量，msg 直接展示给用户。 */
    public BizException(int code, String msg) {
        super(msg);
        this.code = code;
    }

    /** 给 GlobalExceptionHandler 取业务码。 */
    public int getCode() {
        return code;
    }
}