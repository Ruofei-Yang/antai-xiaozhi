package com.antai.xiaozhi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 对应表 member */
@Data
public class Member {
    private Long id;
    private String openid;
    private String name;
    private String role;
    private String phone;
    private String avatarUrl;
    private String slogan;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** status=1 才算启用；拦截器用它判断停用账号。 */
    public boolean isEnabled() {
        return status != null && status == 1;
    }
}