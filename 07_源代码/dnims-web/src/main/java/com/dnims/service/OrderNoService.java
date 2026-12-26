package com.dnims.service;

import com.dnims.repository.InboundRepository;
import com.dnims.repository.OutboundRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 业务单号生成器：入库单号 INyyyyMMddNNN，出库单号 OUTyyyyMMddNNN。
 *
 * <p>单号在业务事务内生成，方法使用 synchronized 保证单实例并发下不重复；
 * 数据库唯一约束（uk_inbound_no / uk_outbound_no）是最终防线，冲突时整个业务事务回滚。
 * 若部署多个应用实例，可进一步改为独立的号段表或数据库序列。
 */
@Service
public class OrderNoService {

    private final InboundRepository inboundRepository;
    private final OutboundRepository outboundRepository;

    public OrderNoService(InboundRepository inboundRepository, OutboundRepository outboundRepository) {
        this.inboundRepository = inboundRepository;
        this.outboundRepository = outboundRepository;
    }

    public synchronized String nextInboundNo(LocalDate date) {
        String prefix = "IN" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
        String maxNo = inboundRepository.findMaxNoByPrefix(prefix);
        return prefix + String.format("%03d", nextSequence(maxNo, prefix));
    }

    public synchronized String nextOutboundNo(LocalDate date) {
        String prefix = "OUT" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
        String maxNo = outboundRepository.findMaxNoByPrefix(prefix);
        return prefix + String.format("%03d", nextSequence(maxNo, prefix));
    }

    private int nextSequence(String maxNo, String prefix) {
        if (maxNo == null || maxNo.length() <= prefix.length()) {
            return 1;
        }
        try {
            return Integer.parseInt(maxNo.substring(prefix.length())) + 1;
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
