package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.common.RequireRole;
import com.dnims.common.Roles;
import com.dnims.config.AuthInterceptor;
import com.dnims.model.SysUser;
import com.dnims.model.UserForm;
import com.dnims.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * M1 用户管理（仅管理员）。
 */
@Controller
@RequestMapping("/users")
@RequireRole(Roles.ADMIN)
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", userService.listAll());
        return "users/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        UserForm form = new UserForm();
        form.setRole(Roles.OPERATOR);
        form.setUserStatus(1);
        model.addAttribute("form", form);
        prepareForm(model, true);
        return "users/form";
    }

    @GetMapping("/{userId}/edit")
    public String editForm(@PathVariable long userId, Model model) {
        SysUser user = userService.get(userId);
        model.addAttribute("form", userService.toForm(user));
        model.addAttribute("editingUser", user);
        prepareForm(model, false);
        return "users/form";
    }

    /**
     * 新增或修改用户：userId 为空表示新增，否则为修改。
     * 新增时必须填写初始密码；修改时用户名只读，密码通过单独的“重置密码”表单修改。
     */
    @PostMapping("/save")
    public String save(@ModelAttribute("form") UserForm form, BindingResult bindingResult, Model model,
                       HttpSession session, RedirectAttributes redirectAttributes) {
        boolean creating = form.getUserId() == null;
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "输入格式不正确，请检查后重试");
            prepareForm(model, creating);
            return "users/form";
        }
        try {
            if (creating) {
                userService.create(form);
                redirectAttributes.addFlashAttribute("success", "用户【" + form.getUsername().trim() + "】创建成功");
            } else {
                SysUser current = (SysUser) session.getAttribute(AuthInterceptor.SESSION_USER);
                userService.update(form, current.getUserId());
                redirectAttributes.addFlashAttribute("success", "用户资料已更新");
            }
            return "redirect:/users";
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            if (creating) {
                // 不在页面上回显密码
                form.setPassword(null);
                form.setConfirmPassword(null);
            } else {
                SysUser editingUser = userService.get(form.getUserId());
                model.addAttribute("editingUser", editingUser);
                form.setUsername(editingUser.getUsername());
            }
            prepareForm(model, creating);
            return "users/form";
        }
    }

    @PostMapping("/{userId}/reset-password")
    public String resetPassword(@PathVariable long userId,
                                @RequestParam("password") String password,
                                @RequestParam("confirmPassword") String confirmPassword,
                                RedirectAttributes redirectAttributes) {
        try {
            userService.resetPassword(userId, password, confirmPassword);
            redirectAttributes.addFlashAttribute("success", "密码已重置，下次登录请使用新密码");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/users/" + userId + "/edit";
    }

    private void prepareForm(Model model, boolean creating) {
        model.addAttribute("creating", creating);
    }
}
