package com.waypoint.knowledge;

import java.time.LocalDateTime;

public class KnowledgeAttachment {
    private Long id;
    private Long knowledgeEntryId;
    private String filename;
    private String contentType;
    private String storagePath;
    private LocalDateTime uploadedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getKnowledgeEntryId() { return knowledgeEntryId; }
    public void setKnowledgeEntryId(Long knowledgeEntryId) { this.knowledgeEntryId = knowledgeEntryId; }
    public String getFilename() { return filename; }
    public void setFilename(String filename) { this.filename = filename; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(LocalDateTime uploadedAt) { this.uploadedAt = uploadedAt; }
}
