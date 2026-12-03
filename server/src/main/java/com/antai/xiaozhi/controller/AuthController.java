package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.common.UserContext;
import com.antai.xiaozhi.controller.dto.LoginRequest;
import com.antai.xiaozhi.controller.dto.LoginResp;
import com.antai.xiaozhi.controller.dto.MemberVO;
import com.antai.xiaozhi.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录与当前用户。
 * 上游：小程序登录页；下游：AuthService.login / AuthService.me。
 * /login 是拦截器唯一放行的接口，其余都要 Bearer token。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** 免登录接口 */
    @PostMapping("/login")
    public Result<LoginResp> login(@RequestBody(required = false) LoginRequest req) {
        // 没传 body 时直接按“缺少 code”处理，避免 NullPointerException 变成 500。
        return Result.ok(authService.login(req == null ? null : req.code()));
    }

    /** 需要 token：验证拦截器是否真的生效 */
    @GetMapping("/me")
    public Result<MemberVO> me() {
        return Result.ok(authService.me(UserContext.requireMemberId()));
    }

    /**
     * 退出登录：JWT 无状态，服务端其实什么都不用做，前端删掉 token 就行。
     * 留这个接口是为了让前端代码语义完整；真要「立刻失效」得加黑名单。
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.ok();
    }
}