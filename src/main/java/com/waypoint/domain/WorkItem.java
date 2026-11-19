package com.waypoint.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WorkItem {
    private Object id;
    private String externalId;
    private String sourceSystem;
    private Long tenantId;
    private WorkItemType type;
    private String title;
    private String description;
    private WorkItemStatus status;
    private List<Object> blockedByIds = new ArrayList<>();
    private int blockingCount;
    private FieldValue<LocalDate> deadline;
    private FieldValue<Integer> businessValue;
    private FieldValue<Integer> stakeholderPriority;
    private FieldValue<Double> effortEstimate;
    private double progressPercent;
    private Map<String, Object> customFields = new HashMap<>();
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static Builder builder() {
        return new Builder();
    }

    public Object getId() { return id; }
    public void setId(Object id) { this.id = id; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getSourceSystem() { return sourceSystem; }
    public void setSourceSystem(String sourceSystem) { this.sourceSystem = sourceSystem; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public WorkItemType getType() { return type; }
    public void setType(WorkItemType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public WorkItemStatus getStatus() { return status; }
    public void setStatus(WorkItemStatus status) { this.status = status; }
    public List<Object> getBlockedByIds() { return blockedByIds; }
    public void setBlockedByIds(List<Object> blockedByIds) { this.blockedByIds = blockedByIds; }
    public int getBlockingCount() { return blockingCount; }
    public void setBlockingCount(int blockingCount) { this.blockingCount = blockingCount; }
    public FieldValue<LocalDate> getDeadline() { return deadline; }
    public void setDeadline(FieldValue<LocalDate> deadline) { this.deadline = deadline; }
    public FieldValue<Integer> getBusinessValue() { return businessValue; }
    public void setBusinessValue(FieldValue<Integer> businessValue) { this.businessValue = businessValue; }
    public FieldValue<Integer> getStakeholderPriority() { return stakeholderPriority; }
    public void setStakeholderPriority(FieldValue<Integer> stakeholderPriority) { this.stakeholderPriority = stakeholderPriority; }
    public FieldValue<Double> getEffortEstimate() { return effortEstimate; }
    public void setEffortEstimate(FieldValue<?> effortEstimate) {
        if (effortEstimate == null) {
            this.effortEstimate = null;
        } else if (effortEstimate.getValue() instanceof Number n) {
            this.effortEstimate = FieldValue.of(n.doubleValue(), effortEstimate.getStatus(), effortEstimate.getConfidence(), effortEstimate.getRationale());
        } else if (effortEstimate.getValue() == null) {
            this.effortEstimate = FieldValue.of(null, effortEstimate.getStatus(), effortEstimate.getConfidence(), effortEstimate.getRationale());
        }
    }
    public double getProgressPercent() { return progressPercent; }
    public void setProgressPercent(double progressPercent) { this.progressPercent = progressPercent; }
    public Map<String, Object> getCustomFields() { return customFields; }
    public void setCustomFields(Map<String, Object> customFields) { this.customFields = customFields; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public static class Builder {
        private final WorkItem item = new WorkItem();

        public Builder id(Object id) { item.id = id; return this; }
        public Builder externalId(String externalId) { item.externalId = externalId; return this; }
        public Builder sourceSystem(String sourceSystem) { item.sourceSystem = sourceSystem; return this; }
        public Builder tenantId(Long tenantId) { item.tenantId = tenantId; return this; }
        public Builder type(WorkItemType type) { item.type = type; return this; }
        public Builder title(String title) { item.title = title; return this; }
        public Builder description(String description) { item.description = description; return this; }
        public Builder status(WorkItemStatus status) { item.status = status; return this; }
        public Builder blockedByIds(List<?> blockedByIds) {
            item.blockedByIds = blockedByIds == null ? new ArrayList<>() : new ArrayList<>(blockedByIds);
            return this;
        }
        public Builder blockingCount(int blockingCount) { item.blockingCount = blockingCount; return this; }
        public Builder deadline(FieldValue<LocalDate> deadline) { item.deadline = deadline; return this; }
        public Builder businessValue(FieldValue<Integer> businessValue) { item.businessValue = businessValue; return this; }
        public Builder stakeholderPriority(FieldValue<Integer> stakeholderPriority) { item.stakeholderPriority = stakeholderPriority; return this; }
        public Builder effortEstimate(FieldValue<?> effortEstimate) {
            item.setEffortEstimate(effortEstimate);
            return this;
        }
        public Builder progressPercent(double progressPercent) { item.progressPercent = progressPercent; return this; }
        public Builder customFields(Map<String, Object> customFields) { item.customFields = customFields; return this; }
        public Builder createdAt(LocalDateTime createdAt) { item.createdAt = createdAt; return this; }
        public Builder updatedAt(LocalDateTime updatedAt) { item.updatedAt = updatedAt; return this; }
        public WorkItem build() { return item; }
    }
}
