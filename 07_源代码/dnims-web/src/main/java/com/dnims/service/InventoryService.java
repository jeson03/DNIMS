package com.dnims.service;

import com.dnims.model.Product;
import com.dnims.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * M4 库存查询与预警服务。
 * 预警不单独建表，而是实时比较启用商品的 stock_quantity 与 safety_stock。
 */
@Service
public class InventoryService {

    private final ProductRepository productRepository;

    public InventoryService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public List<Product> query(String keyword, Long categoryId, Integer status, boolean onlyWarning, String sort) {
        return productRepository.search(keyword, categoryId, status, onlyWarning, sort);
    }

    public List<Product> lowStockWarnings() {
        return productRepository.findLowStock();
    }

    public long countLowStock() {
        return productRepository.countLowStock();
    }
}
