package com.antai.xiaozhi.service;

import com.antai.xiaozhi.auth.JwtUtil;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.controller.dto.LoginResp;
import com.antai.xiaozhi.controller.dto.MemberVO;
import com.antai.xiaozhi.entity.Member;
import com.antai.xiaozhi.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 登录与当前用户信息。
 *
 * 上游：AuthController /api/auth/login、/api/auth/me；
 * 下游：WxService.code2Openid → MemberMapper 查成员 → JwtUtil.create 签 token。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final WxService wxService;
    private final MemberMapper memberMapper;
    private final JwtUtil jwtUtil;

    /**
     * 登录三步：
     * 1. code → openid（问微信）
     * 2. openid → member（查本地表，查不到就是「没绑定」）
     * 3. 签发 token
     */
    public LoginResp login(String code) {
        if (code == null || code.isBlank()) {
            throw new BizException(ErrorCode.BAD_PARAM, "缺少 code");
        }
        String openid = wxService.code2Openid(code);
        Member member = memberMapper.findByOpenid(openid);
        if (member == null) {
            throw new BizException(ErrorCode.NOT_BOUND, "你还不是门店成员，请联系店长开通");
        }
        if (!member.isEnabled()) {
            throw new BizException(ErrorCode.NOT_BOUND, "账号已停用，请联系店长");
        }
        String token = jwtUtil.create(member.getId(), member.getRole());
        return new LoginResp(token, MemberVO.from(member));
    }

    /** 当前登录人：拦截器已查过一次，这里再查是为了拿到最新昵称/角色。 */
    public MemberVO me(Long memberId) {
        Member member = memberMapper.findById(memberId);
        if (member == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        if (!member.isEnabled()) {
            throw new BizException(ErrorCode.NOT_BOUND, "账号已停用，请联系店长");
        }
        return MemberVO.from(member);
    }
}