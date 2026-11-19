package com.waypoint.api.dto;

import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.WorkItem;

import java.util.List;

public class PrioritizeResponse {
    private String batchId;
    private Long tenantId;
    private String scoringMethod;
    private List<ItemPriorityResult> items;

    public static class ItemPriorityResult {
        private WorkItem workItem;
        private PriorityResult result;
        private boolean needsFieldReview;

        public WorkItem getWorkItem() { return workItem; }
        public void setWorkItem(WorkItem workItem) { this.workItem = workItem; }
        public PriorityResult getResult() { return result; }
        public void setResult(PriorityResult result) { this.result = result; }
        public boolean isNeedsFieldReview() { return needsFieldReview; }
        public void setNeedsFieldReview(boolean needsFieldReview) { this.needsFieldReview = needsFieldReview; }
    }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getScoringMethod() { return scoringMethod; }
    public void setScoringMethod(String scoringMethod) { this.scoringMethod = scoringMethod; }
    public List<ItemPriorityResult> getItems() { return items; }
    public void setItems(List<ItemPriorityResult> items) { this.items = items; }
}
