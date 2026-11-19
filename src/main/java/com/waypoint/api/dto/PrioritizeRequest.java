package com.waypoint.api.dto;

import com.waypoint.domain.WorkItem;

import java.util.List;

public class PrioritizeRequest {
    private Long tenantId;
    private String sourceSystem;
    private List<WorkItem> items;

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getSourceSystem() { return sourceSystem; }
    public void setSourceSystem(String sourceSystem) { this.sourceSystem = sourceSystem; }
    public List<WorkItem> getItems() { return items; }
    public void setItems(List<WorkItem> items) { this.items = items; }
}
