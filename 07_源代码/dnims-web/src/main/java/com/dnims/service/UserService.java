package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.common.NotFoundException;
import com.dnims.common.Roles;
import com.dnims.common.Validators;
import com.dnims.model.SysUser;
import com.dnims.model.UserForm;
import com.dnims.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * M1 用户资料维护服务（仅管理员可使用，由 Controller 上的 @RequireRole 控制入口）。
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<SysUser> listAll() {
        return userRepository.findAll();
    }

    public SysUser get(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("用户不存在（编号 " + userId + "）"));
    }

    public UserForm toForm(SysUser user) {
        UserForm form = new UserForm();
        form.setUserId(user.getUserId());
        form.setUsername(user.getUsername());
        form.setRealName(user.getRealName());
        form.setRole(user.getRole());
        form.setUserStatus(user.getUserStatus());
        return form;
    }

    /** 新增用户：校验用户名唯一、密码策略，密码经 bcrypt 哈希后入库。 */
    @Transactional
    public long create(UserForm form) {
        String username = Validators.requireText(form.getUsername(), "用户名", 50);
        if (!username.matches("[A-Za-z0-9_]{2,30}")) {
            throw new BusinessException("用户名只能包含字母、数字、下划线，长度 2-30 位");
        }
        String realName = Validators.requireText(form.getRealName(), "姓名", 50);
        String role = requireRole(form.getRole());
        int status = Validators.requireStatus(form.getUserStatus(), "账号状态");
        Validators.validatePassword(form.getPassword(), form.getConfirmPassword());

        if (userRepository.countByUsername(username, null) > 0) {
            throw new BusinessException("用户名【" + username + "】已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setRealName(realName);
        user.setRole(role);
        user.setUserStatus(status);
        try {
            return userRepository.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("用户名【" + username + "】已存在");
        }
    }

    /**
     * 修改用户资料与角色/状态。
     * 安全规则：不能停用或降级当前登录账号；系统必须至少保留一个启用状态的管理员。
     */
    @Transactional
    public void update(UserForm form, long currentUserId) {
        if (form.getUserId() == null) {
            throw new BusinessException("缺少用户编号");
        }
        SysUser target = get(form.getUserId());
        String realName = Validators.requireText(form.getRealName(), "姓名", 50);
        String role = requireRole(form.getRole());
        int status = Validators.requireStatus(form.getUserStatus(), "账号状态");

        if (target.getUserId() == currentUserId && (status != 1 || !Roles.ADMIN.equals(role))) {
            throw new BusinessException("不能停用或降级当前登录的管理员账号");
        }
        boolean losesActiveAdmin = Roles.ADMIN.equals(target.getRole()) && target.isEnabled()
                && (!Roles.ADMIN.equals(role) || status != 1);
        if (losesActiveAdmin && userRepository.countActiveAdmins() <= 1) {
            throw new BusinessException("系统至少需要保留一个启用状态的管理员账号");
        }
        userRepository.updateBasicInfo(target.getUserId(), realName, role, status);
    }

    /** 管理员重置指定用户的密码，只保存新的 bcrypt 哈希。 */
    @Transactional
    public void resetPassword(long userId, String password, String confirmPassword) {
        SysUser target = get(userId);
        Validators.validatePassword(password, confirmPassword);
        userRepository.updatePassword(target.getUserId(), passwordEncoder.encode(password));
    }

    private String requireRole(String role) {
        if (role == null || !Roles.isValid(role)) {
            throw new BusinessException("请选择正确的用户角色");
        }
        return role;
    }
}
