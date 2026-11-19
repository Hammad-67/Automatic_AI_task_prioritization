package com.waypoint.knowledge.dto;

public class CreateKnowledgeEntryRequest {
    private Long tenantId;
    private Object workItemId;
    private String title;
    private String stepsFollowed;
    private String issuesFaced;
    private String solutionsUsed;
    private String tags;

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
}
