package com.antai.xiaozhi.common;

/**
 * 错误码约定，前端按这个判断分支。
 */
public final class ErrorCode {

    /** 未登录 / token 过期 / token 非法 */
    public static final int UNAUTHORIZED = 1001;
    /** 无权限 */
    public static final int FORBIDDEN = 1002;
    /** 未绑定门店成员 / 账号停用 */
    public static final int NOT_BOUND = 1003;
    /** 微信登录失败 */
    public static final int WX_LOGIN_FAILED = 1004;
    /** 参数错误 */
    public static final int BAD_PARAM = 2001;
    /** 房源已存在（返回 data 里带 existingId） */
    public static final int DUPLICATE = 4001;
    /** 链接抓取失败：需要登录、验证码、页面不存在等 */
    public static final int LINK_FETCH_FAILED = 3003;
    /** 页面抓到但没有可读文字 */
    public static final int LINK_EMPTY = 3004;
    /** 链接解析被关闭 */
    public static final int LINK_DISABLED = 3005;
    /** 触发频率限制 */
    public static final int RATE_LIMITED = 4003;
    /** 大模型调用失败（key 无效、余额不足、超时、返回坏 JSON） */
    public static final int AI_FAILED = 3006;
    /** 截图识别 / 语音转写失败 */
    public static final int MEDIA_FAILED = 3007;

    /** 常量容器，禁止实例化。 */
    private ErrorCode() {
    }
}