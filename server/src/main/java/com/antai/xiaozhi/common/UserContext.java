package com.antai.xiaozhi.common;

/**
 * 请求级上下文：拦截器解析 token 后把 memberId 放进来，
 * Controller/Service 直接取，不用每个方法都传参数。
 * 注意：用完必须在 afterCompletion 里 clear，否则线程池复用会串号。
 */
public final class UserContext {

    private static final ThreadLocal<Long> HOLDER = new ThreadLocal<>();

    /** 工具类，禁止实例化。 */
    private UserContext() {
    }

    /** 由 AuthInterceptor 在验签通过后写入。 */
    public static void setMemberId(Long memberId) {
        HOLDER.set(memberId);
    }

    /** 取当前登录成员；未登录返回 null，由调用方决定是否报错。 */
    public static Long getMemberId() {
        return HOLDER.get();
    }

    /** 必须登录的场景用它：未登录直接抛 UNAUTHORIZED。 */
    public static Long requireMemberId() {
        Long id = HOLDER.get();
        if (id == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        return id;
    }

    /** 请求结束必须清，防止 Tomcat 复用线程时串到下一个用户。 */
    public static void clear() {
        HOLDER.remove();
    }
}