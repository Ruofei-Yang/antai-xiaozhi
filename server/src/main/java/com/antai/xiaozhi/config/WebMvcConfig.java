package com.antai.xiaozhi.config;

import com.antai.xiaozhi.auth.AuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器注册：/api/** 全部过 AuthInterceptor，只有登录接口放行。
 *
 * 上游：Spring MVC 启动时读取；下游：AuthInterceptor 解析 JWT 并写入 UserContext。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    /** 注册鉴权拦截器；新增免登录接口时只改这里的白名单。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                // 白名单：只有登录接口不需要 token
                .excludePathPatterns("/api/auth/login");
    }
}