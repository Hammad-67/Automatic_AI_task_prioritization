package com.waypoint.knowledge;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class KnowledgeEntry {
    private Long id;
    private Long tenantId;
    private Object workItemId;
    private String title;
    private String stepsFollowed;
    private String issuesFaced;
    private String solutionsUsed;
    private String tags;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();
    private List<KnowledgeAttachment> attachments = new ArrayList<>();

    public KnowledgeEntry() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getStepsFollowed() { return stepsFollowed; }
    public void setStepsFollowed(String stepsFollowed) { this.stepsFollowed = stepsFollowed; }
    public String getIssuesFaced() { return issuesFaced; }
    public void setIssuesFaced(String issuesFaced) { this.issuesFaced = issuesFaced; }
    public String getSolutionsUsed() { return solutionsUsed; }
    public void setSolutionsUsed(String solutionsUsed) { this.solutionsUsed = solutionsUsed; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public List<KnowledgeAttachment> getAttachments() { return attachments; }
    public void setAttachments(List<KnowledgeAttachment> attachments) { this.attachments = attachments; }
}
