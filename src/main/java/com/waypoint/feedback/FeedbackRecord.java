package com.waypoint.feedback;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "feedback_records", indexes = {
        @Index(name = "idx_feedback_batch_tenant", columnList = "batch_id, tenant_id"),
        @Index(name = "idx_feedback_tenant", columnList = "tenant_id")
})
public class FeedbackRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "batch_id", nullable = false, length = 128)
    private String batchId;

    @Column(name = "work_item_id", nullable = false, length = 255)
    private String workItemId;

    @Column(name = "review_status", nullable = false, length = 32)
    private String reviewStatus = "PENDING";

    @Column(name = "auto_rank")
    private Integer autoRank;

    @Column(name = "manager_rank")
    private Integer managerRank;

    private Double score;

    @Convert(converter = FeatureSnapshotConverter.class)
    @Column(name = "feature_snapshot", columnDefinition = "TEXT")
    private Map<String, Double> featureSnapshot = new HashMap<>();

    @Column(name = "created_at", nullable = false)
    private LocalDate createdAt = LocalDate.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId == null ? null : String.valueOf(workItemId); }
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
