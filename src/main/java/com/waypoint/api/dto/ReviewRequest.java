package com.waypoint.api.dto;

import java.util.List;

public class ReviewRequest {
    private Long tenantId;
    private String batchId;
    private List<Decision> decisions;

    public static class Decision {
        private Object workItemId;
        private String reviewStatus;
        private Integer managerRank;
        private boolean markComplete;
        private java.util.Map<String, Object> correctedFields;

        public Object getWorkItemId() { return workItemId; }
        public void setWorkItemId(Object workItemId) { this.workItemId = workItemId; }
        public String getReviewStatus() { return reviewStatus; }
        public void setReviewStatus(String reviewStatus) { this.reviewStatus = reviewStatus; }
        public Integer getManagerRank() { return managerRank; }
        public void setManagerRank(Integer managerRank) { this.managerRank = managerRank; }
        public boolean isMarkComplete() { return markComplete; }
        public void setMarkComplete(boolean markComplete) { this.markComplete = markComplete; }
        public java.util.Map<String, Object> getCorrectedFields() { return correctedFields; }
        public void setCorrectedFields(java.util.Map<String, Object> correctedFields) { this.correctedFields = correctedFields; }
    }

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public List<Decision> getDecisions() { return decisions; }
    public void setDecisions(List<Decision> decisions) { this.decisions = decisions; }
}
