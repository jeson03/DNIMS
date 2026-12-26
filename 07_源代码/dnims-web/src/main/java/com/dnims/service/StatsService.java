package com.dnims.service;

import com.dnims.common.BusinessException;
import com.dnims.model.CategoryStatRow;
import com.dnims.model.ProductStatRow;
import com.dnims.model.StatsSummary;
import com.dnims.repository.StatsRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * M5 统计分析服务：按时间范围汇总出入库数量、参考金额和商品/分类维度统计。
 */
@Service
public class StatsService {

    /** “全部时间”快捷范围，覆盖系统可能使用的业务日期。 */
    public static final LocalDate ALL_FROM = LocalDate.of(2000, 1, 1);
    public static final LocalDate ALL_TO = LocalDate.of(2099, 12, 31);

    private final StatsRepository statsRepository;

    public StatsService(StatsRepository statsRepository) {
        this.statsRepository = statsRepository;
    }

    public StatsSummary summary(LocalDate from, LocalDate to) {
        requireRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        StatsRepository.InboundTotals in = statsRepository.inboundTotals(start, end);
        StatsRepository.OutboundTotals out = statsRepository.outboundTotals(start, end);
        StatsRepository.ProductCounts products = statsRepository.productCounts();

        StatsSummary summary = new StatsSummary();
        summary.setTotalInboundOrders(in.orderCount());
        summary.setTotalInboundQty(in.totalQty());
        summary.setTotalInboundAmount(in.totalAmount());
        summary.setTotalOutboundOrders(out.orderCount());
        summary.setTotalOutboundQty(out.totalQty());
        summary.setProductTotal(products.total());
        summary.setProductActive(products.active());
        summary.setLowStockCount(statsRepository.lowStockCount());
        return summary;
    }

    public List<ProductStatRow> productStats(LocalDate from, LocalDate to) {
        requireRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<ProductStatRow> rows = statsRepository.productStats(start, end);

        // 计算页面条形图宽度百分比：相对本范围内最大入库量 / 最大出库量
        BigDecimal maxInbound = BigDecimal.ZERO;
        BigDecimal maxOutbound = BigDecimal.ZERO;
        for (ProductStatRow row : rows) {
            if (row.getInboundQty().compareTo(maxInbound) > 0) {
                maxInbound = row.getInboundQty();
            }
            if (row.getOutboundQty().compareTo(maxOutbound) > 0) {
                maxOutbound = row.getOutboundQty();
            }
        }
        for (ProductStatRow row : rows) {
            row.setInboundPct(percent(row.getInboundQty(), maxInbound));
            row.setOutboundPct(percent(row.getOutboundQty(), maxOutbound));
        }
        return rows;
    }

    public List<CategoryStatRow> categoryStats(LocalDate from, LocalDate to) {
        requireRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        return statsRepository.categoryStats(start, end);
    }

    private int percent(BigDecimal value, BigDecimal max) {
        if (max.signum() == 0 || value.signum() == 0) {
            return 0;
        }
        // 正数至少显示 1% 的条宽，避免极小值在图表中完全看不见
        int pct = value.multiply(BigDecimal.valueOf(100))
                .divide(max, 0, RoundingMode.HALF_UP)
                .intValue();
        return Math.max(pct, 1);
    }

    private void requireRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new BusinessException("请选择完整的统计起止日期");
        }
        if (from.isAfter(to)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
    }
}
