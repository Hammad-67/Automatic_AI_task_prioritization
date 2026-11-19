package com.waypoint.api.dto;

import java.util.List;

public class ReviewResponse {
    private Long tenantId;
    private String batchId;
    private List<String> updatedItems;

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public List<String> getUpdatedItems() { return updatedItems; }
    public void setUpdatedItems(List<String> updatedItems) { this.updatedItems = updatedItems; }
}
