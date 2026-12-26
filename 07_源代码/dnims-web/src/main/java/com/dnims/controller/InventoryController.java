package com.dnims.controller;

import com.dnims.model.Product;
import com.dnims.service.CategoryService;
import com.dnims.service.InventoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * M4 库存查询与低库存预警。
 */
@Controller
@RequestMapping("/inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final CategoryService categoryService;

    public InventoryController(InventoryService inventoryService, CategoryService categoryService) {
        this.inventoryService = inventoryService;
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(name = "warning", required = false) String warning,
                       @RequestParam(required = false) String sort,
                       Model model) {
        boolean onlyWarning = "1".equals(warning);
        List<Product> products = inventoryService.query(keyword, categoryId, status, onlyWarning, sort);
        model.addAttribute("products", products);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("status", status);
        model.addAttribute("warning", onlyWarning ? "1" : "");
        model.addAttribute("sort", sort == null || sort.isBlank() ? "code" : sort);
        model.addAttribute("totalCount", products.size());
        return "inventory/list";
    }

    @GetMapping("/warnings")
    public String warnings(Model model) {
        model.addAttribute("warnings", inventoryService.lowStockWarnings());
        return "inventory/warnings";
    }
}
