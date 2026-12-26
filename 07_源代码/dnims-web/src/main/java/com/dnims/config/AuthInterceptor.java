package com.dnims.config;

import com.dnims.common.ForbiddenException;
import com.dnims.common.RequireRole;
import com.dnims.model.SysUser;
import com.dnims.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 登录状态与角色权限拦截器（服务端权限校验入口）。
 *
 * <p>处理逻辑：
 * 1. 未登录用户访问受保护页面时重定向到登录页；
 * 2. 每次请求从数据库重新读取当前用户，账号被停用/删除后已有会话立即失效；
 * 3. 检查 Controller 类或方法上的 @RequireRole 注解，角色不匹配时抛出 ForbiddenException，由全局异常处理返回 403 页面。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String SESSION_USER = "loginUser";
    public static final String SESSION_REDIRECT = "redirectAfterLogin";

    private final UserRepository userRepository;

    public AuthInterceptor(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        HttpSession session = request.getSession(false);
        SysUser sessionUser = session == null ? null : (SysUser) session.getAttribute(SESSION_USER);

        if (sessionUser == null) {
            if ("GET".equalsIgnoreCase(request.getMethod())) {
                String uri = request.getRequestURI();
                String query = request.getQueryString();
                request.getSession(true).setAttribute(SESSION_REDIRECT, query == null ? uri : uri + "?" + query);
            }
            response.sendRedirect(request.getContextPath() + "/login");
            return false;
        }

        // 每次请求重新读取用户，保证角色调整、账号停用立即生效
        SysUser fresh = userRepository.findById(sessionUser.getUserId()).orElse(null);
        if (fresh == null || !fresh.isEnabled()) {
            session.invalidate();
            response.sendRedirect(request.getContextPath() + "/login?disabled=1");
            return false;
        }
        fresh.setPasswordHash(null);
        session.setAttribute(SESSION_USER, fresh);

        RequireRole required = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (required == null) {
            required = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (required != null && !Arrays.asList(required.value()).contains(fresh.getRole())) {
            throw new ForbiddenException("当前账号（" + fresh.getRoleLabel() + "）没有访问该功能的权限");
        }
        return true;
    }
}
