package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.common.RequireRole;
import com.dnims.common.Roles;
import com.dnims.common.NotFoundException;
import com.dnims.config.AuthInterceptor;
import com.dnims.model.InboundDetailForm;
import com.dnims.model.InboundForm;
import com.dnims.model.InboundOrder;
import com.dnims.model.Product;
import com.dnims.model.SysUser;
import com.dnims.service.CategoryService;
import com.dnims.service.InboundService;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 入库管理：所有登录用户可查询入库单；管理员、库存操作员可登记入库。
 */
@Controller
@RequestMapping("/inbound")
public class InboundController {

    private final InboundService inboundService;
    private final ProductService productService;
    private final CategoryService categoryService;

    public InboundController(InboundService inboundService, ProductService productService,
                             CategoryService categoryService) {
        this.inboundService = inboundService;
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String no,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       Model model) {
        List<InboundOrder> orders;
        try {
            orders = inboundService.search(no, from, to);
        } catch (BusinessException e) {
            orders = List.of();
            model.addAttribute("error", e.getMessage());
        }
        model.addAttribute("orders", orders);
        model.addAttribute("no", no == null ? "" : no);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        return "inbound/list";
    }

    @GetMapping("/new")
    @RequireRole({Roles.ADMIN, Roles.OPERATOR})
    public String createForm(@RequestParam(required = false) Long productId,
                             @RequestParam(name = "productIds", required = false) List<Long> productIds,
                             Model model) {
        InboundForm form = new InboundForm();
        form.setInboundTime(LocalDateTime.now().withSecond(0).withNano(0));
        List<Long> requestedIds = new ArrayList<>();
        if (productId != null) {
            requestedIds.add(productId);
        }
        if (productIds != null) {
            for (Long id : productIds) {
                if (id != null && !requestedIds.contains(id)) {
                    requestedIds.add(id);
                }
            }
        }
        boolean prefilled = false;
        for (Long requestedId : requestedIds) {
            // 从低库存预警页“去入库”/批量入库进入：自动预填商品、建议补货数量（缺口，至少 1）与参考单价
            try {
                Product product = productService.get(requestedId);
                if (product.isEnabled()) {
                    BigDecimal shortage = product.getSafetyStock().subtract(product.getStockQuantity());
                    if (shortage.compareTo(BigDecimal.ZERO) <= 0) {
                        shortage = BigDecimal.ONE;
                    } else {
                        shortage = shortage.setScale(0, RoundingMode.CEILING);
                    }
                    InboundDetailForm detail = new InboundDetailForm();
                    detail.setProductId(requestedId);
                    detail.setQuantity(shortage);
                    detail.setUnitPrice(product.getUnitPrice() == null ? BigDecimal.ZERO : product.getUnitPrice());
                    form.getDetails().add(detail);
                    prefilled = true;
                }
            } catch (NotFoundException ignored) {
                // 商品不存在时忽略该预填项
            }
        }
        if (form.getDetails().isEmpty()) {
            form.getDetails().add(new InboundDetailForm());
        }
        if (prefilled) {
            form.setInboundRemark("低库存补货");
        }
        model.addAttribute("form", form);
        prepareForm(model);
        return "inbound/form";
    }

    @PostMapping
    @RequireRole({Roles.ADMIN, Roles.OPERATOR})
    public String create(@ModelAttribute("form") InboundForm form, BindingResult bindingResult,
                         Model model, HttpSession session, RedirectAttributes redirectAttributes) {
        prepareForm(model);
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "输入格式不正确，请检查入库时间和明细数量后重试");
            ensureAtLeastOneRow(form);
            return "inbound/form";
        }
        SysUser operator = (SysUser) session.getAttribute(AuthInterceptor.SESSION_USER);
        try {
            long inboundId = inboundService.create(form, operator.getUserId());
            InboundOrder order = inboundService.get(inboundId);
            redirectAttributes.addFlashAttribute("success",
                    "入库登记成功，入库单号 " + order.getInboundNo() + "，商品库存已在同一事务中增加");
            return "redirect:/inbound/" + inboundId;
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            ensureAtLeastOneRow(form);
            return "inbound/form";
        }
    }

    @GetMapping("/{inboundId}")
    public String detail(@PathVariable long inboundId, Model model) {
        model.addAttribute("order", inboundService.get(inboundId));
        model.addAttribute("details", inboundService.getDetails(inboundId));
        return "inbound/detail";
    }

    private void prepareForm(Model model) {
        model.addAttribute("products", productService.listEnabled());
        model.addAttribute("categories", categoryService.listAll());
    }

    private void ensureAtLeastOneRow(InboundForm form) {
        if (form.getDetails() == null || form.getDetails().isEmpty()) {
            form.setDetails(new java.util.ArrayList<>());
            form.getDetails().add(new InboundDetailForm());
        }
    }
}
