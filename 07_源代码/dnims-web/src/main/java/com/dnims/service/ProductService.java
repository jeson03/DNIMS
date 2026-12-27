package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.common.NotFoundException;
import com.dnims.common.Validators;
import com.dnims.model.Product;
import com.dnims.model.ProductForm;
import com.dnims.repository.CategoryRepository;
import com.dnims.repository.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * M2 商品资料管理服务。
 * 商品资料可新增、修改、停用；当前库存 stock_quantity 不在此服务中修改。
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    public List<Product> search(String keyword, Long categoryId, Integer status, boolean onlyWarning, String sort) {
        return productRepository.search(keyword, categoryId, status, onlyWarning, sort);
    }

    /** 启用状态的商品列表，用于入库/出库表单的下拉选择。 */
    public List<Product> listEnabled() {
        return productRepository.findEnabled();
    }

    public Product get(long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("商品不存在（编号 " + productId + "）"));
    }

    public ProductForm toForm(Product product) {
        ProductForm form = new ProductForm();
        form.setProductId(product.getProductId());
        form.setProductCode(product.getProductCode());
        form.setProductName(product.getProductName());
        form.setCategoryId(product.getCategoryId());
        form.setSpecification(product.getSpecification());
        form.setUnit(product.getUnit());
        form.setUnitPrice(product.getUnitPrice());
        form.setSafetyStock(product.getSafetyStock());
        form.setProductStatus(product.getProductStatus());
        return form;
    }

    /**
     * 新增商品：初始库存固定为 0.00，只能通过入库业务增加。
     */
    @Transactional
    public long create(ProductForm form) {
        Product product = validateAndBuild(form, null);
        try {
            return productRepository.insert(product);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("商品编码【" + product.getProductCode() + "】已存在");
        }
    }

    /**
     * 入库/出库页面快速新增自定义商品：启用状态、库存固定为 0，
     * 商品编码留空时自动生成下一个 P 编号；其余校验与商品资料新增一致。
     */
    @Transactional
    public long quickCreate(ProductForm form) {
        if (form == null) {
            throw new BusinessException("商品信息不能为空");
        }
        form.setProductId(null);
        form.setProductStatus(1);
        if (form.getUnitPrice() == null) {
            form.setUnitPrice(BigDecimal.ZERO);
        }
        if (form.getSafetyStock() == null) {
            form.setSafetyStock(BigDecimal.ZERO);
        }
        if (form.getProductCode() == null || form.getProductCode().trim().isEmpty()) {
            form.setProductCode(generateNextProductCode());
        }
        return create(form);
    }

    private String generateNextProductCode() {
        List<String> codes = productRepository.findAllCodes();
        int max = 0;
        Pattern pattern = Pattern.compile("^P(\\d+)$");
        for (String code : codes) {
            Matcher m = pattern.matcher(code);
            if (m.matches()) {
                try {
                    max = Math.max(max, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                    // 超出常规编号范围的编码不影响自动编号
                }
            }
        }
        String candidate;
        int next = max + 1;
        do {
            candidate = String.format("P%03d", next++);
        } while (codes.contains(candidate));
        return candidate;
    }

    /**
     * 修改商品资料：包括停用/启用商品、调整安全库存，但不修改 stock_quantity。
     */
    @Transactional
    public void update(ProductForm form) {
        if (form.getProductId() == null) {
            throw new BusinessException("缺少商品编号");
        }
        Product existing = get(form.getProductId());
        Product product = validateAndBuild(form, existing.getProductId());
        product.setProductId(existing.getProductId());
        try {
            productRepository.update(product);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("商品编码【" + product.getProductCode() + "】已存在");
        }
    }

    /**
     * 删除商品：已有入库/出库记录或库存不为 0 的商品不允许删除，应改为停用。
     * 数据库外键 RESTRICT 与 stock_quantity >= 0 检查约束提供最终保护。
     */
    @Transactional
    public void delete(long productId) {
        Product product = get(productId);
        if (productRepository.countStockRecords(productId) > 0) {
            throw new BusinessException("商品【" + product.getProductName() + "】已有入库或出库业务记录，不能删除；如不再使用请改为停用");
        }
        if (product.getStockQuantity() != null && product.getStockQuantity().signum() > 0) {
            throw new BusinessException("商品【" + product.getProductName() + "】当前库存不为 0，不能删除；请先通过出库业务处理库存或改为停用");
        }
        try {
            productRepository.deleteById(productId);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("该商品已被业务单据引用，不能删除；如不再使用请改为停用");
        }
    }

    private Product validateAndBuild(ProductForm form, Long excludeProductId) {
        String code = Validators.requireText(form.getProductCode(), "商品编码", 40);
        if (!code.matches("[A-Za-z0-9_-]{1,40}")) {
            throw new BusinessException("商品编码只能包含字母、数字、短横线和下划线");
        }
        String name = Validators.requireText(form.getProductName(), "商品名称", 100);
        if (form.getCategoryId() == null) {
            throw new BusinessException("请选择商品分类");
        }
        if (categoryRepository.findById(form.getCategoryId()).isEmpty()) {
            throw new BusinessException("所选商品分类不存在");
        }
        String spec = Validators.optionalText(form.getSpecification(), "规格型号", 100);
        String unit = Validators.requireText(form.getUnit(), "计量单位", 20);
        BigDecimal unitPrice = Validators.requireDecimal(form.getUnitPrice(), "参考单价",
                BigDecimal.ZERO, Validators.MAX_DECIMAL_10_2, false);
        BigDecimal safetyStock = Validators.requireInteger(form.getSafetyStock(), "安全库存",
                BigDecimal.ZERO, Validators.MAX_INTEGER_10, false);
        int status = Validators.requireStatus(form.getProductStatus(), "商品状态");

        if (productRepository.countByCode(code, excludeProductId) > 0) {
            throw new BusinessException("商品编码【" + code + "】已存在");
        }

        Product product = new Product();
        product.setProductCode(code);
        product.setProductName(name);
        product.setCategoryId(form.getCategoryId());
        product.setSpecification(spec);
        product.setUnit(unit);
        product.setUnitPrice(unitPrice);
        product.setSafetyStock(safetyStock);
        product.setProductStatus(status);
        return product;
    }
}
