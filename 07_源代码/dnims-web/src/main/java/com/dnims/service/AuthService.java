package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.model.SysUser;
import com.dnims.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * M1 登录认证服务：使用 bcrypt 校验密码，不保存、不比较明文密码。
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 校验用户名和密码。用户名不存在与密码错误返回同一提示，避免泄露账号是否存在。
     *
     * @return 校验通过的用户（已清除 passwordHash，可放入 Session）
     */
    public SysUser login(String username, String password) {
        if (username == null || username.trim().isEmpty() || password == null || password.isEmpty()) {
            throw new BusinessException("请输入用户名和密码");
        }
        SysUser user = userRepository.findByUsername(username.trim()).orElse(null);
        // 用户不存在与密码错误返回同一提示，不通过提示差异泄露用户名是否存在
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (!user.isEnabled()) {
            throw new BusinessException("账号已停用，请联系管理员");
        }
        user.setPasswordHash(null);
        return user;
    }
}
