package com.antai.xiaozhi.auth;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.UserContext;
import com.antai.xiaozhi.entity.Member;
import com.antai.xiaozhi.mapper.MemberMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 所有 /api/** 的守门人（登录接口除外）。
 *
 * 上游：WebMvcConfig 注册；
 * 下游：JwtUtil 验签 → MemberMapper 查账号状态 → UserContext 放 memberId。
 *
 * 为什么每次请求都查一次 member：JWT 是无状态的，签发后服务端无法感知“账号被停用”。
 * 这里用一次主键查询换“停用立即生效”；数据量上来后可改成 Redis 黑名单/短期缓存。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private static final String PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final MemberMapper memberMapper;

    /** 请求进入 Controller 前：验 Bearer token → 查成员 → 停用拦截 → 写入 UserContext。 */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(PREFIX)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        JwtUtil.Claims claims = jwtUtil.parse(header.substring(PREFIX.length()));
        if (claims == null || claims.memberId() == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }

        // 每次请求确认账号仍存在且启用；停用后旧 token 立即失效。
        Member member = memberMapper.findById(claims.memberId());
        if (member == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户不存在，请重新登录");
        }
        if (!member.isEnabled()) {
            throw new BizException(ErrorCode.NOT_BOUND, "账号已停用，请联系店长");
        }

        UserContext.setMemberId(member.getId());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }
}