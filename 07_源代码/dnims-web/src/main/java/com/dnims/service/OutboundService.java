package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.common.NotFoundException;
import com.dnims.common.Validators;
import com.dnims.model.OutboundDetail;
import com.dnims.model.OutboundDetailForm;
import com.dnims.model.OutboundForm;
import com.dnims.model.OutboundOrder;
import com.dnims.model.Product;
import com.dnims.repository.OutboundRepository;
import com.dnims.repository.ProductRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 出库业务服务。
 *
 * <p>出库处理流程（与详细设计 10.2 一致）：
 * 校验明细 → 开启事务 → 对每条明细执行带库存条件的原子扣减并检查受影响行数
 * → 扣减全部成功后写入出库单主表及明细 → 提交；任一步失败回滚（库存恢复、不产生有效出库单）。
 */
@Service
public class OutboundService {

    private record Item(int line, long productId, BigDecimal quantity) {
    }

    private final OutboundRepository outboundRepository;
    private final ProductRepository productRepository;
    private final OrderNoService orderNoService;

    public OutboundService(OutboundRepository outboundRepository, ProductRepository productRepository,
                           OrderNoService orderNoService) {
        this.outboundRepository = outboundRepository;
        this.productRepository = productRepository;
        this.orderNoService = orderNoService;
    }

    /**
     * 创建出库单并扣减库存。
     *
     * @param form           页面提交的出库单表单
     * @param operatorUserId 当前登录用户编号，作为经办人写入 outbound_user_id
     * @return 新出库单的主键 outbound_id
     */
    @Transactional
    public long create(OutboundForm form, long operatorUserId) {
        LocalDateTime outboundTime = form.getOutboundTime();
        if (outboundTime == null) {
            throw new BusinessException("请选择出库时间");
        }
        String remark = Validators.optionalText(form.getOutboundRemark(), "出库备注", 255);
        List<Item> items = validateAndNormalize(form.getDetails());

        // 先逐条原子扣减库存。任何一条库存不足都会抛出异常并回滚整个事务，
        // 之前已扣减的库存全部恢复，也不会写入出库单。
        for (Item item : items) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new BusinessException(
                            "第 " + item.line() + " 行：商品不存在（编号 " + item.productId() + "）"));
            if (!product.isEnabled()) {
                throw new BusinessException("第 " + item.line() + " 行：商品【" + product.getProductName() + "】已停用，不能出库");
            }

            int rows = productRepository.decreaseStock(item.productId(), item.quantity());
            if (rows != 1) {
                // 受影响行数为 0：可能是并发下商品被停用/删除，或库存不足；重新读取以给出准确提示
                Product current = productRepository.findById(item.productId()).orElse(null);
                if (current == null) {
                    throw new BusinessException("第 " + item.line() + " 行：商品不存在，出库失败");
                }
                if (!current.isEnabled()) {
                    throw new BusinessException("第 " + item.line() + " 行：商品【" + current.getProductName() + "】已停用，不能出库");
                }
                throw new BusinessException("第 " + item.line() + " 行：商品【" + current.getProductName() + "】库存不足，当前库存 "
                        + current.getStockText() + " " + current.getUnit() + "，本次出库 "
                        + item.quantity().setScale(2, RoundingMode.HALF_UP).toPlainString() + " " + current.getUnit());
            }
        }

        // 库存扣减全部成功后，再写出库单主表和明细；写入失败同样回滚库存扣减
        String orderNo = orderNoService.nextOutboundNo(outboundTime.toLocalDate());
        OutboundOrder order = new OutboundOrder();
        order.setOutboundNo(orderNo);
        order.setOutboundTime(outboundTime);
        order.setOutboundUserId(operatorUserId);
        order.setOutboundRemark(remark);

        long outboundId;
        try {
            outboundId = outboundRepository.insertOrder(order);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("出库单号生成冲突，请重试");
        }

        for (Item item : items) {
            OutboundDetail detail = new OutboundDetail();
            detail.setOutboundId(outboundId);
            detail.setProductId(item.productId());
            detail.setOutboundQuantity(item.quantity());
            outboundRepository.insertDetail(detail);
        }
        return outboundId;
    }

    private List<Item> validateAndNormalize(List<OutboundDetailForm> details) {
        List<Item> items = new ArrayList<>();
        if (details == null) {
            throw new BusinessException("请至少添加一条出库商品明细");
        }
        for (int i = 0; i < details.size(); i++) {
            OutboundDetailForm d = details.get(i);
            if (d == null) {
                continue;
            }
            if (d.getProductId() == null && d.getQuantity() == null) {
                continue;
            }
            int line = i + 1;
            if (d.getProductId() == null) {
                throw new BusinessException("第 " + line + " 行：请选择出库商品");
            }
            if (d.getQuantity() == null) {
                throw new BusinessException("第 " + line + " 行：请输入出库数量");
            }
            BigDecimal qty = Validators.requireDecimal(d.getQuantity(), "第 " + line + " 行出库数量",
                    BigDecimal.ZERO, Validators.MAX_DECIMAL_10_2, true);
            items.add(new Item(line, d.getProductId(), qty));
        }
        if (items.isEmpty()) {
            throw new BusinessException("请至少添加一条出库商品明细");
        }
        return items;
    }

    /** 按出库单号前缀、出库日期范围查询出库单（日期可空）。 */
    public List<OutboundOrder> search(String noKeyword, LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        LocalDateTime fromTime = from == null ? null : from.atStartOfDay();
        LocalDateTime toTime = to == null ? null : to.plusDays(1).atStartOfDay();
        return outboundRepository.search(noKeyword, fromTime, toTime);
    }

    public OutboundOrder get(long outboundId) {
        return outboundRepository.findById(outboundId)
                .orElseThrow(() -> new NotFoundException("出库单不存在（编号 " + outboundId + "）"));
    }

    public List<OutboundDetail> getDetails(long outboundId) {
        return outboundRepository.findDetailsByOrderId(outboundId);
    }
}
