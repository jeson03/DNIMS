package com.dnims.config;

import com.dnims.model.SysUser;
import com.dnims.repository.ProductRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 所有页面共享的模型数据：当前登录用户、低库存预警数量（用于导航栏角标）。
 */
@ControllerAdvice
public class GlobalModelAdvice {

    private final ProductRepository productRepository;

    public GlobalModelAdvice(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @ModelAttribute
    public void addCommonAttributes(HttpSession session, Model model) {
        Object user = session.getAttribute(AuthInterceptor.SESSION_USER);
        if (user instanceof SysUser sysUser) {
            model.addAttribute("loginUser", sysUser);
        }
        try {
            model.addAttribute("lowStockCount", productRepository.countLowStock());
        } catch (Exception e) {
            // 数据库异常时由具体业务查询抛出并进入错误页；这里仅避免导航栏角标再次报错
            model.addAttribute("lowStockCount", 0L);
        }
    }
}
