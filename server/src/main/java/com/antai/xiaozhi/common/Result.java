package com.antai.xiaozhi.common;

/**
 * 统一响应体。前端只需要判断 code 是否等于 0。
 */
public record Result<T>(int code, String msg, T data) {

    /** 成功并带回数据。 */
    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "ok", data);
    }

    /** 成功但无数据，例如更新状态、删除。 */
    public static Result<Void> ok() {
        return new Result<>(0, "ok", null);
    }

    /** 失败并只给错误信息。 */
    public static <T> Result<T> fail(int code, String msg) {
        return new Result<>(code, msg, null);
    }

    /** 失败但需要带回数据，例如去重时返回已有房源 id */
    public static <T> Result<T> fail(int code, String msg, T data) {
        return new Result<>(code, msg, data);
    }
}