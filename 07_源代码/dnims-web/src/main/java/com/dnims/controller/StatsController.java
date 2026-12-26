package com.dnims.controller;

import com.dnims.common.BusinessException;
import com.dnims.model.CategoryStatRow;
import com.dnims.model.ProductStatRow;
import com.dnims.model.StatsSummary;
import com.dnims.service.StatsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

/**
 * M5 统计分析：按时间范围统计入库、出库、库存与预警情况。
 */
@Controller
@RequestMapping("/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping
    public String index(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                        Model model) {
        LocalDate today = LocalDate.now();
        LocalDate defaultFrom = today.withDayOfMonth(1);
        LocalDate useFrom = from == null ? defaultFrom : from;
        LocalDate useTo = to == null ? today : to;

        String pageError = null;
        if (useFrom.isAfter(useTo)) {
            pageError = "开始日期不能晚于结束日期，已恢复显示本月数据";
            useFrom = defaultFrom;
            useTo = today;
        }

        StatsSummary summary = statsService.summary(useFrom, useTo);
        List<ProductStatRow> productStats = statsService.productStats(useFrom, useTo);
        // 出库排行图按“期间出库量”单独降序排列（与按入库量排序的明细表区分）
        List<ProductStatRow> outboundRanking = productStats.stream()
                .filter(r -> r.getOutboundQty() != null && r.getOutboundQty().signum() > 0)
                .sorted(java.util.Comparator.comparing(ProductStatRow::getOutboundQty).reversed()
                        .thenComparing(ProductStatRow::getInboundQty, java.util.Comparator.reverseOrder())
                        .thenComparing(ProductStatRow::getProductCode))
                .toList();
        List<CategoryStatRow> categoryStats = statsService.categoryStats(useFrom, useTo);
        boolean hasInbound = productStats.stream().anyMatch(r -> r.getInboundQty().signum() > 0);
        boolean hasOutbound = !outboundRanking.isEmpty();

        model.addAttribute("summary", summary);
        model.addAttribute("productStats", productStats);
        model.addAttribute("outboundRanking", outboundRanking);
        model.addAttribute("categoryStats", categoryStats);
        model.addAttribute("hasInbound", hasInbound);
        model.addAttribute("hasOutbound", hasOutbound);
        model.addAttribute("from", useFrom);
        model.addAttribute("to", useTo);
        model.addAttribute("allFrom", StatsService.ALL_FROM);
        model.addAttribute("allTo", StatsService.ALL_TO);
        if (pageError != null) {
            model.addAttribute("error", pageError);
        }
        return "stats/index";
    }
}
