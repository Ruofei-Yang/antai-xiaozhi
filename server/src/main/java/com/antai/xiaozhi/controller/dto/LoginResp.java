package com.antai.xiaozhi.controller.dto;

/**
 * 登录响应：token 给前端存 storage，member 用于首屏显示姓名/角色。
 *
 * @param token  JWT，后续请求放 Authorization: Bearer 里
 * @param member 当前成员信息
 */
public record LoginResp(String token, MemberVO member) {
}
