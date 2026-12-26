package com.dnims.model;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 新增入库单表单。
 */
public class InboundForm {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime inboundTime;

    private String inboundRemark;

    private List<InboundDetailForm> details = new ArrayList<>();

    public LocalDateTime getInboundTime() {
        return inboundTime;
    }

    public void setInboundTime(LocalDateTime inboundTime) {
        this.inboundTime = inboundTime;
    }

    public String getInboundRemark() {
        return inboundRemark;
    }

    public void setInboundRemark(String inboundRemark) {
        this.inboundRemark = inboundRemark;
    }

    public List<InboundDetailForm> getDetails() {
        return details;
    }

    public void setDetails(List<InboundDetailForm> details) {
        this.details = details == null ? new ArrayList<>() : details;
    }
}
