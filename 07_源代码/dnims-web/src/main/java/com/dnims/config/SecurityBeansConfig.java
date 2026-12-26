package com.dnims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码哈希组件配置。
 * 只引入 spring-security-crypto 的 BCrypt 实现，不使用 Spring Security 的登录过滤器链；
 * 登录、会话和角色校验由本项目的 AuthService / AuthInterceptor 完成。
 */
@Configuration
public class SecurityBeansConfig {

    /** bcrypt 强度 12，与初始化数据中的演示账号哈希强度一致。 */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
