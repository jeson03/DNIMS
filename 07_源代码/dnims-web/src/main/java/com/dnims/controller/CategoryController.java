package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.common.RequireRole;
import com.dnims.common.Roles;
import com.dnims.model.CategoryForm;
import com.dnims.model.ProductCategory;
import com.dnims.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * M2 商品分类管理：所有登录用户可查看，管理员可新增、修改、删除。
 */
@Controller
@RequestMapping("/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("categories", categoryService.listAll());
        return "categories/list";
    }

    @GetMapping("/new")
    @RequireRole(Roles.ADMIN)
    public String createForm(Model model) {
        model.addAttribute("form", new CategoryForm());
        prepareForm(model, true);
        return "categories/form";
    }

    @GetMapping("/{categoryId}/edit")
    @RequireRole(Roles.ADMIN)
    public String editForm(@PathVariable long categoryId, Model model) {
        ProductCategory category = categoryService.get(categoryId);
        CategoryForm form = categoryService.toForm(category);
        model.addAttribute("form", form);
        prepareForm(model, false);
        return "categories/form";
    }

    /** categoryId 为空表示新增，否则为修改。 */
    @PostMapping("/save")
    @RequireRole(Roles.ADMIN)
    public String save(@ModelAttribute("form") CategoryForm form, BindingResult bindingResult, Model model,
                       RedirectAttributes redirectAttributes) {
        boolean creating = form.getCategoryId() == null;
        if (bindingResult.hasErrors()) {
            model.addAttribute("error", "输入格式不正确，请检查后重试");
            prepareForm(model, creating);
            return "categories/form";
        }
        try {
            if (creating) {
                categoryService.create(form);
                redirectAttributes.addFlashAttribute("success", "商品分类【" + form.getCategoryName().trim() + "】创建成功");
            } else {
                categoryService.update(form);
                redirectAttributes.addFlashAttribute("success", "商品分类已更新");
            }
            return "redirect:/categories";
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            prepareForm(model, creating);
            return "categories/form";
        }
    }

    @PostMapping("/{categoryId}/delete")
    @RequireRole(Roles.ADMIN)
    public String delete(@PathVariable long categoryId, RedirectAttributes redirectAttributes) {
        try {
            categoryService.delete(categoryId);
            redirectAttributes.addFlashAttribute("success", "商品分类已删除");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/categories";
    }

    private void prepareForm(Model model, boolean creating) {
        model.addAttribute("creating", creating);
    }
}
