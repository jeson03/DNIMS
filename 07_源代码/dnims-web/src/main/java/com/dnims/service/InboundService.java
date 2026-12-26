package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.common.NotFoundException;
import com.dnims.common.Validators;
import com.dnims.model.InboundDetail;
import com.dnims.model.InboundDetailForm;
import com.dnims.model.InboundForm;
import com.dnims.model.InboundOrder;
import com.dnims.model.Product;
import com.dnims.repository.InboundRepository;
import com.dnims.repository.ProductRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 入库业务服务。
 *
 * <p>入库处理流程（与详细设计 10.1 一致）：
 * 校验明细 → 开启事务 → 写入入库单主表 → 逐条写入明细并增加商品库存 → 提交；任一步失败回滚。
 */
@Service
public class InboundService {

    private record Item(int line, long productId, BigDecimal quantity, BigDecimal unitPrice) {
    }

    private final InboundRepository inboundRepository;
    private final ProductRepository productRepository;
    private final OrderNoService orderNoService;

    public InboundService(InboundRepository inboundRepository, ProductRepository productRepository,
                          OrderNoService orderNoService) {
        this.inboundRepository = inboundRepository;
        this.productRepository = productRepository;
        this.orderNoService = orderNoService;
    }

    /**
     * 创建入库单并增加库存。单据主表、明细表和库存更新在同一事务中完成。
     *
     * @param form           页面提交的入库单表单
     * @param operatorUserId 当前登录用户编号，作为经办人写入 inbound_user_id，不信任页面传入
     * @return 新入库单的主键 inbound_id
     */
    @Transactional
    public long create(InboundForm form, long operatorUserId) {
        LocalDateTime inboundTime = form.getInboundTime();
        if (inboundTime == null) {
            throw new BusinessException("请选择入库时间");
        }
        String remark = Validators.optionalText(form.getInboundRemark(), "入库备注", 255);
        List<Item> items = validateAndNormalize(form.getDetails());

        // 预检查：商品必须存在且处于启用状态；条件更新时数据库还会再次检查 product_status = 1
        for (Item item : items) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new BusinessException(
                            "第 " + item.line() + " 行：商品不存在（编号 " + item.productId() + "）"));
            if (!product.isEnabled()) {
                throw new BusinessException("第 " + item.line() + " 行：商品【" + product.getProductName() + "】已停用，不能入库");
            }
        }

        String orderNo = orderNoService.nextInboundNo(inboundTime.toLocalDate());
        InboundOrder order = new InboundOrder();
        order.setInboundNo(orderNo);
        order.setInboundTime(inboundTime);
        order.setInboundUserId(operatorUserId);
        order.setInboundRemark(remark);

        long inboundId;
        try {
            inboundId = inboundRepository.insertOrder(order);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("入库单号生成冲突，请重试");
        }

        for (Item item : items) {
            InboundDetail detail = new InboundDetail();
            detail.setInboundId(inboundId);
            detail.setProductId(item.productId());
            detail.setInboundQuantity(item.quantity());
            detail.setUnitPrice(item.unitPrice());
            inboundRepository.insertDetail(detail);

            int rows = productRepository.increaseStock(item.productId(), item.quantity());
            if (rows != 1) {
                // 抛出运行时异常 → Spring 事务回滚：已写入的主表、明细和库存变更全部撤销
                throw new BusinessException("第 " + item.line() + " 行：商品不存在或已停用，入库失败");
            }
        }
        return inboundId;
    }

    private List<Item> validateAndNormalize(List<InboundDetailForm> details) {
        List<Item> items = new ArrayList<>();
        if (details == null) {
            throw new BusinessException("请至少添加一条入库商品明细");
        }
        for (int i = 0; i < details.size(); i++) {
            InboundDetailForm d = details.get(i);
            if (d == null) {
                continue;
            }
            // 整行为空视为未填写的空行，忽略
            if (d.getProductId() == null && d.getQuantity() == null && d.getUnitPrice() == null) {
                continue;
            }
            int line = i + 1;
            if (d.getProductId() == null) {
                throw new BusinessException("第 " + line + " 行：请选择入库商品");
            }
            if (d.getQuantity() == null) {
                throw new BusinessException("第 " + line + " 行：请输入入库数量");
            }
            BigDecimal qty = Validators.requireDecimal(d.getQuantity(), "第 " + line + " 行入库数量",
                    BigDecimal.ZERO, Validators.MAX_DECIMAL_10_2, true);
            BigDecimal price = null;
            if (d.getUnitPrice() != null) {
                price = Validators.requireDecimal(d.getUnitPrice(), "第 " + line + " 行参考单价",
                        BigDecimal.ZERO, Validators.MAX_DECIMAL_10_2, false);
            }
            items.add(new Item(line, d.getProductId(), qty, price));
        }
        if (items.isEmpty()) {
            throw new BusinessException("请至少添加一条入库商品明细");
        }
        return items;
    }

    /** 按入库单号前缀、入库日期范围查询入库单（日期可空）。 */
    public List<InboundOrder> search(String noKeyword, LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        LocalDateTime fromTime = from == null ? null : from.atStartOfDay();
        LocalDateTime toTime = to == null ? null : to.plusDays(1).atStartOfDay();
        return inboundRepository.search(noKeyword, fromTime, toTime);
    }

    public InboundOrder get(long inboundId) {
        return inboundRepository.findById(inboundId)
                .orElseThrow(() -> new NotFoundException("入库单不存在（编号 " + inboundId + "）"));
    }

    public List<InboundDetail> getDetails(long inboundId) {
        return inboundRepository.findDetailsByOrderId(inboundId);
    }
}
