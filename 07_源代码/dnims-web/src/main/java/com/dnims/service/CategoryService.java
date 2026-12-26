package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.common.NotFoundException;
import com.dnims.common.Validators;
import com.dnims.model.CategoryForm;
import com.dnims.model.ProductCategory;
import com.dnims.repository.CategoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * M2 商品分类管理服务。
 */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<ProductCategory> listAll() {
        return categoryRepository.findAll();
    }

    public ProductCategory get(long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("商品分类不存在（编号 " + categoryId + "）"));
    }

    public CategoryForm toForm(ProductCategory category) {
        CategoryForm form = new CategoryForm();
        form.setCategoryId(category.getCategoryId());
        form.setCategoryName(category.getCategoryName());
        form.setCategoryDesc(category.getCategoryDesc());
        return form;
    }

    @Transactional
    public long create(CategoryForm form) {
        String name = Validators.requireText(form.getCategoryName(), "分类名称", 50);
        String desc = Validators.optionalText(form.getCategoryDesc(), "分类说明", 255);
        if (categoryRepository.countByName(name, null) > 0) {
            throw new BusinessException("分类名称【" + name + "】已存在");
        }
        ProductCategory category = new ProductCategory();
        category.setCategoryName(name);
        category.setCategoryDesc(desc);
        try {
            return categoryRepository.insert(category);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("分类名称【" + name + "】已存在");
        }
    }

    @Transactional
    public void update(CategoryForm form) {
        if (form.getCategoryId() == null) {
            throw new BusinessException("缺少分类编号");
        }
        ProductCategory existing = get(form.getCategoryId());
        String name = Validators.requireText(form.getCategoryName(), "分类名称", 50);
        String desc = Validators.optionalText(form.getCategoryDesc(), "分类说明", 255);
        if (categoryRepository.countByName(name, existing.getCategoryId()) > 0) {
            throw new BusinessException("分类名称【" + name + "】已存在");
        }
        try {
            categoryRepository.update(existing.getCategoryId(), name, desc);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("分类名称【" + name + "】已存在");
        }
    }

    /**
     * 删除分类：仅允许删除没有商品引用的分类。
     * 商品表外键为 ON DELETE RESTRICT，即使绕过业务检查数据库也会拒绝删除。
     */
    @Transactional
    public void delete(long categoryId) {
        get(categoryId);
        int productCount = categoryRepository.countProducts(categoryId);
        if (productCount > 0) {
            throw new BusinessException("该分类下还有 " + productCount + " 个商品，不能删除；请先调整这些商品的分类");
        }
        try {
            categoryRepository.deleteById(categoryId);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("该分类已被商品引用，不能删除");
        }
    }
}
