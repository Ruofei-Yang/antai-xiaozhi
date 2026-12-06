package com.antai.xiaozhi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 对应表 member */
@Data
public class Member {
    private Long id;
    // 微信 openid，登录时用来识别同一个经纪人；不返回给前端
    private String openid;
    // 真实姓名，列表/带看记录里展示
    private String name;
    // 经纪人 / 店长等岗位文本，目前只用于展示
    private String role;
    private String phone;
    private String avatarUrl;
    private String slogan;
    // 1=启用，0=停用；停用账号即使 token 合法也会被拦截器挡住
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** status=1 才算启用；拦截器用它判断停用账号。 */
    public boolean isEnabled() {
        return status != null && status == 1;
    }
}