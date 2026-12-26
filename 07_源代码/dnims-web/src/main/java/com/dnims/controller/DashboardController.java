package com.dnims.controller;

import com.dnims.model.InboundOrder;
import com.dnims.model.OutboundOrder;
import com.dnims.model.Product;
import com.dnims.model.StatsSummary;
import com.dnims.service.InboundService;
import com.dnims.service.InventoryService;
import com.dnims.service.OutboundService;
import com.dnims.service.StatsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.util.List;

/**
 * 工作台：展示库存概览、今日业务、低库存提醒与最近单据。
 */
@Controller
public class DashboardController {

    private final StatsService statsService;
    private final InboundService inboundService;
    private final OutboundService outboundService;
    private final InventoryService inventoryService;

    public DashboardController(StatsService statsService, InboundService inboundService,
                               OutboundService outboundService, InventoryService inventoryService) {
        this.statsService = statsService;
        this.inboundService = inboundService;
        this.outboundService = outboundService;
        this.inventoryService = inventoryService;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        LocalDate today = LocalDate.now();

        StatsSummary todayStats = statsService.summary(today, today);
        StatsSummary overall = statsService.summary(StatsService.ALL_FROM, StatsService.ALL_TO);

        List<InboundOrder> recentInbound = inboundService.search(null, null, null)
                .stream().limit(5).toList();
        List<OutboundOrder> recentOutbound = outboundService.search(null, null, null)
                .stream().limit(5).toList();
        List<Product> warnings = inventoryService.lowStockWarnings()
                .stream().limit(6).toList();

        model.addAttribute("today", today);
        model.addAttribute("todayStats", todayStats);
        model.addAttribute("overall", overall);
        model.addAttribute("recentInbound", recentInbound);
        model.addAttribute("recentOutbound", recentOutbound);
        model.addAttribute("warnings", warnings);
        model.addAttribute("warningTotal", overall.getLowStockCount());
        return "dashboard";
    }
}
