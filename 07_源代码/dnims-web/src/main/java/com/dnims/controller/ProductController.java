package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.common.RequireRole;
import com.dnims.common.Roles;
import com.dnims.model.Product;
import com.dnims.model.ProductForm;
import com.dnims.service.CategoryService;
import com.dnims.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M2 商品资料管理：所有登录用户可查看，管理员可新增、修改、删除。
 * 商品表单不包含当前库存字段，当前库存只能由入库/出库业务事务修改。
 */
@Controller
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;
    private final CategoryService categoryService;

    public ProductController(ProductService productService, CategoryService categoryService) {
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) Integer status,
                       Model model) {
        model.addAttribute("products", productService.search(keyword, categoryId, status, false, "code"));
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("status", status);
        return "products/list";
    }

    @GetMapping("/new")
    @RequireRole(Roles.ADMIN)
    public String createForm(Model model) {
        ProductForm form = new ProductForm();
        form.setUnitPrice(BigDecimal.ZERO);
        form.setSafetyStock(BigDecimal.ZERO);
        form.setProductStatus(1);
        model.addAttribute("form", form);
        prepareForm(model, true);
        return "products/form";
    }

    @GetMapping("/{productId}/edit")
    @RequireRole(Roles.ADMIN)
    public String editForm(@PathVariable long productId, Model model) {
        Product product = productService.get(productId);
        model.addAttribute("form", productService.toForm(product));
        model.addAttribute("editingProduct", product);
        prepareForm(model, false);
        return "products/form";
    }

    /** productId 为空表示新增，否则为修改。 */
    @PostMapping("/save")
    @RequireRole(Roles.ADMIN)
    public String save(@ModelAttribute("form") ProductForm form, BindingResult bindingResult, Model model,
                       RedirectAttributes redirectAttributes) {
        boolean creating = form.getProductId() == null;
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "输入格式不正确，请检查数值字段后重试");
            prepareForm(model, creating);
            return "products/form";
        }
        try {
            if (creating) {
                productService.create(form);
                redirectAttributes.addFlashAttribute("success",
                        "商品【" + form.getProductName().trim() + "】创建成功，初始库存为 0，可通过入库业务增加库存");
            } else {
                productService.update(form);
                redirectAttributes.addFlashAttribute("success", "商品资料已更新");
            }
            return "redirect:/products";
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            if (!creating) {
                Product editingProduct = productService.get(form.getProductId());
                model.addAttribute("editingProduct", editingProduct);
            }
            prepareForm(model, creating);
            return "products/form";
        }
    }

    /**
     * 入库/出库页面内联“新增自定义商品”接口（ADMIN / OPERATOR）。
     * 返回 JSON 商品信息，前端将其加入下拉框并自动选中。
     */
    @PostMapping("/quick-create")
    @ResponseBody
    @RequireRole({Roles.ADMIN, Roles.OPERATOR})
    public ResponseEntity<Map<String, Object>> quickCreate(@ModelAttribute("quickProduct") ProductForm form,
                                                           BindingResult bindingResult) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (bindingResult.hasErrors()) {
            body.put("error", "输入格式不正确，请检查参考单价、安全库存后重试");
            return ResponseEntity.badRequest().body(body);
        }
        try {
            long productId = productService.quickCreate(form);
            Product product = productService.get(productId);
            body.put("productId", product.getProductId());
            body.put("productCode", product.getProductCode());
            body.put("productName", product.getProductName());
            body.put("specification", product.getSpecification() == null ? "" : product.getSpecification());
            body.put("unit", product.getUnit());
            body.put("stockText", product.getStockText());
            body.put("stockQuantity", product.getStockQuantity());
            return ResponseEntity.ok(body);
        } catch (BusinessException e) {
            body.put("error", e.getMessage());
            return ResponseEntity.badRequest().body(body);
        }
    }

    @PostMapping("/{productId}/delete")
    @RequireRole(Roles.ADMIN)
    public String delete(@PathVariable long productId, RedirectAttributes redirectAttributes) {
        try {
            productService.delete(productId);
            redirectAttributes.addFlashAttribute("success", "商品已删除");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/products";
    }

    private void prepareForm(Model model, boolean creating) {
        model.addAttribute("creating", creating);
        model.addAttribute("categories", categoryService.listAll());
    }
}
