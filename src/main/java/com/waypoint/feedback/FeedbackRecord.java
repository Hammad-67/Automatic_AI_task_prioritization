package com.waypoint.feedback;

import java.time.LocalDate;
import java.util.Map;

public class FeedbackRecord {
    private Long id;
    private Long tenantId;
    private String batchId;
    private Object workItemId;
    private String reviewStatus = "PENDING";
    private Integer autoRank;
    private Integer managerRank;
    private Double score;
    private Map<String, Double> featureSnapshot;
    private LocalDate createdAt = LocalDate.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId; }
    public String getReviewStatus() { return reviewStatus; }
    public void setReviewStatus(String reviewStatus) { this.reviewStatus = reviewStatus; }
    public Integer getAutoRank() { return autoRank; }
    public void setAutoRank(Integer autoRank) { this.autoRank = autoRank; }
    public Integer getManagerRank() { return managerRank; }
    public void setManagerRank(Integer managerRank) { this.managerRank = managerRank; }
    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }
    public Map<String, Double> getFeatureSnapshot() { return featureSnapshot; }
    public void setFeatureSnapshot(Map<String, Double> featureSnapshot) { this.featureSnapshot = featureSnapshot; }
    public LocalDate getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDate createdAt) { this.createdAt = createdAt; }
}
