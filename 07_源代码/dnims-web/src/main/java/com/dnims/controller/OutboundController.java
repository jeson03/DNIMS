package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.common.RequireRole;
import com.dnims.common.Roles;
import com.dnims.config.AuthInterceptor;
import com.dnims.model.OutboundDetailForm;
import com.dnims.model.OutboundForm;
import com.dnims.model.OutboundOrder;
import com.dnims.model.SysUser;
import com.dnims.service.CategoryService;
import com.dnims.service.OutboundService;
import com.dnims.service.ProductService;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 出库管理：所有登录用户可查询出库单；管理员、库存操作员可登记出库。
 */
@Controller
@RequestMapping("/outbound")
public class OutboundController {

    private final OutboundService outboundService;
    private final ProductService productService;
    private final CategoryService categoryService;

    public OutboundController(OutboundService outboundService, ProductService productService,
                              CategoryService categoryService) {
        this.outboundService = outboundService;
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String no,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       Model model) {
        List<OutboundOrder> orders;
        try {
            orders = outboundService.search(no, from, to);
        } catch (BusinessException e) {
            orders = List.of();
            model.addAttribute("error", e.getMessage());
        }
        model.addAttribute("orders", orders);
        model.addAttribute("no", no == null ? "" : no);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        return "outbound/list";
    }

    @GetMapping("/new")
    @RequireRole({Roles.ADMIN, Roles.OPERATOR})
    public String createForm(Model model) {
        OutboundForm form = new OutboundForm();
        form.setOutboundTime(LocalDateTime.now().withSecond(0).withNano(0));
        form.getDetails().add(new OutboundDetailForm());
        model.addAttribute("form", form);
        prepareForm(model);
        return "outbound/form";
    }

    @PostMapping
    @RequireRole({Roles.ADMIN, Roles.OPERATOR})
    public String create(@ModelAttribute("form") OutboundForm form, BindingResult bindingResult,
                         Model model, HttpSession session, RedirectAttributes redirectAttributes) {
        prepareForm(model);
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "输入格式不正确，请检查出库时间和明细数量后重试");
            ensureAtLeastOneRow(form);
            return "outbound/form";
        }
        SysUser operator = (SysUser) session.getAttribute(AuthInterceptor.SESSION_USER);
        try {
            long outboundId = outboundService.create(form, operator.getUserId());
            OutboundOrder order = outboundService.get(outboundId);
            redirectAttributes.addFlashAttribute("success",
                    "出库登记成功，出库单号 " + order.getOutboundNo() + "，商品库存已同步扣减");
            return "redirect:/outbound/" + outboundId;
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            ensureAtLeastOneRow(form);
            return "outbound/form";
        }
    }

    @GetMapping("/{outboundId}")
    public String detail(@PathVariable long outboundId, Model model) {
        model.addAttribute("order", outboundService.get(outboundId));
        model.addAttribute("details", outboundService.getDetails(outboundId));
        return "outbound/detail";
    }

    private void prepareForm(Model model) {
        model.addAttribute("products", productService.listEnabled());
        model.addAttribute("categories", categoryService.listAll());
    }

    private void ensureAtLeastOneRow(OutboundForm form) {
        if (form.getDetails() == null || form.getDetails().isEmpty()) {
            form.setDetails(new ArrayList<>());
            form.getDetails().add(new OutboundDetailForm());
        }
    }
}
