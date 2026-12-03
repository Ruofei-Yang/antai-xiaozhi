package com.antai.xiaozhi.controller.dto;

import com.antai.xiaozhi.entity.Member;

/** 返回给前端的成员信息，注意不要带 openid 之外的敏感字段 */
public record MemberVO(Long id, String name, String role, String slogan, String avatarUrl) {

    /** Entity → 前端 VO，只挑展示需要的字段。 */
    public static MemberVO from(Member m) {
        return new MemberVO(m.getId(), m.getName(), m.getRole(), m.getSlogan(), m.getAvatarUrl());
    }
}