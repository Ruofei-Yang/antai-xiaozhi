package com.antai.xiaozhi.common;

/**
 * 文本边界工具：所有外部输入在进业务前先在这里收口。
 *
 * 上游：Controller / Service 收到前端、链接页、模型返回的字符串；
 * 下游：数据库、模型请求、日志。统一 trim、判空、限长，避免超长字段撑爆列或内存。
 */
public final class Texts {

    /** 工具类，禁止实例化。 */
    private Texts() {
    }

    /** 空白统一视为 null，避免 “ ” 这种值绕过判空。 */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 必填字段：为空或超过 max 都抛业务异常。 */
    public static String require(String value, int max, String field) {
        //这里就是判空，判空格的方法，虽然不理解为什么。。
        String text = trimToNull(value);
        //判空
        if (text == null) {
            throw new BizException(ErrorCode.BAD_PARAM, field + "不能为空");
        }
        //超出文本上限
        if (text.length() > max) {
            throw new BizException(ErrorCode.BAD_PARAM, field + "不能超过" + max + "个字符");
        }
        return text;
    }

    /** 可选字段：为空返回 null；有值则校验长度。 */
    public static String optional(String value, int max, String field) {
        String text = trimToNull(value);
        if (text != null && text.length() > max) {
            throw new BizException(ErrorCode.BAD_PARAM, field + "不能超过" + max + "个字符");
        }
        return text;
    }

    /** 只截断、不报错，用于合并备注/日志这类“保留前段即可”的内容。 */
    public static String cap(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}