package com.example.labreserve.config;

import com.example.labreserve.common.enums.RoleEnum;
import com.example.labreserve.interceptor.LoginInterceptor;
import com.example.labreserve.interceptor.RoleInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 拦截器注册。
 * 顺序很重要：登录态先判，再判角色，否则未登录用户访问 /admin/** 会得到 403 而不是跳登录页。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LoginInterceptor loginInterceptor;

    public WebConfig(LoginInterceptor loginInterceptor) {
        this.loginInterceptor = loginInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/login", "/register",
                        "/css/**", "/js/**", "/images/**",
                        "/favicon.ico", "/error", "/error/**"
                );

        // /admin/** 仅管理员
        registry.addInterceptor(new RoleInterceptor(RoleEnum.ADMIN))
                .addPathPatterns("/admin/**");

        // /teacher/** 教师与管理员（管理员可以看教师的入口，便于排障）
        registry.addInterceptor(new RoleInterceptor(RoleEnum.TEACHER, RoleEnum.ADMIN))
                .addPathPatterns("/teacher/**");
    }
}
