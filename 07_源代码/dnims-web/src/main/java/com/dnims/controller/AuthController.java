package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.config.AuthInterceptor;
import com.dnims.model.SysUser;
import com.dnims.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * M1 登录/退出控制器。
 * /login 在 AuthInterceptor 中放行；其余页面都需要登录。
 */
@Controller
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(name = "disabled", required = false) String disabled,
                            @RequestParam(name = "logout", required = false) String logout,
                            HttpSession session, Model model) {
        if (session.getAttribute(AuthInterceptor.SESSION_USER) != null) {
            return "redirect:/";
        }
        if ("1".equals(disabled)) {
            model.addAttribute("error", "账号已停用或已被删除，登录状态已失效");
        }
        if ("1".equals(logout)) {
            model.addAttribute("info", "您已安全退出系统");
        }
        return "login";
    }

    @PostMapping("/login")
    public String login(@RequestParam("username") String username,
                        @RequestParam("password") String password,
                        HttpServletRequest request,
                        RedirectAttributes redirectAttributes) {
        try {
            SysUser user = authService.login(username, password);

            // 登录成功：取出登录前想访问的地址，然后更换会话（防止会话固定攻击）
            HttpSession oldSession = request.getSession(false);
            String target = null;
            if (oldSession != null) {
                Object saved = oldSession.getAttribute(AuthInterceptor.SESSION_REDIRECT);
                if (saved instanceof String s && s.startsWith("/") && !s.startsWith("//") && !s.startsWith("/login")) {
                    target = s;
                }
                oldSession.invalidate();
            }
            HttpSession newSession = request.getSession(true);
            newSession.setAttribute(AuthInterceptor.SESSION_USER, user);

            if (target != null) {
                return "redirect:" + target;
            }
            return "redirect:/";
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("username", username);
            return "redirect:/login";
        }
    }

    @PostMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login?logout=1";
    }
}
