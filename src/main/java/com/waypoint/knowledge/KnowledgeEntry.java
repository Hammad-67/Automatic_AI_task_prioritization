package com.waypoint.knowledge;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "knowledge_entries", indexes = {
        @Index(name = "idx_knowledge_tenant", columnList = "tenant_id")
})
public class KnowledgeEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "work_item_id", length = 255)
    private String workItemId;

    @Column(length = 500)
    private String title;

    @Column(name = "steps_followed", columnDefinition = "TEXT")
    private String stepsFollowed;

    @Column(name = "issues_faced", columnDefinition = "TEXT")
    private String issuesFaced;

    @Column(name = "solutions_used", columnDefinition = "TEXT")
    private String solutionsUsed;

    @Column(length = 1000)
    private String tags;

    @Column(name = "created_by", length = 128)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "knowledge_entry_id")
    private List<KnowledgeAttachment> attachments = new ArrayList<>();

    public KnowledgeEntry() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId == null ? null : String.valueOf(workItemId); }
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
