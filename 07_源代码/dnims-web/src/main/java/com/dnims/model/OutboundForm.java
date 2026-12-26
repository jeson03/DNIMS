package com.dnims.model;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 新增出库单表单。
 */
public class OutboundForm {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime outboundTime;

    private String outboundRemark;

    private List<OutboundDetailForm> details = new ArrayList<>();

    public LocalDateTime getOutboundTime() {
        return outboundTime;
    }

    public void setOutboundTime(LocalDateTime outboundTime) {
        this.outboundTime = outboundTime;
    }

    public String getOutboundRemark() {
        return outboundRemark;
    }

    public void setOutboundRemark(String outboundRemark) {
        this.outboundRemark = outboundRemark;
    }

    public List<OutboundDetailForm> getDetails() {
        return details;
    }

    public void setDetails(List<OutboundDetailForm> details) {
        this.details = details == null ? new ArrayList<>() : details;
    }
}
