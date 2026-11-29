package com.waypoint.knowledge.dto;

public class KnowledgeSearchResult {
    private Long knowledgeEntryId;
    private Object workItemId;
    private String title;
    private String snippet;
    private String tags;
    private int relevanceScore;

    public KnowledgeSearchResult() {}

    public KnowledgeSearchResult(Long knowledgeEntryId, Object workItemId, String title, String snippet, int relevanceScore) {
        this(knowledgeEntryId, workItemId, title, snippet, null, relevanceScore);
    }

    public KnowledgeSearchResult(Long knowledgeEntryId, Object workItemId, String title, String snippet, String tags, int relevanceScore) {
        this.knowledgeEntryId = knowledgeEntryId;
        this.workItemId = workItemId;
        this.title = title;
        this.snippet = snippet;
        this.tags = tags;
        this.relevanceScore = relevanceScore;
    }

    public Long getKnowledgeEntryId() { return knowledgeEntryId; }
    public void setKnowledgeEntryId(Long knowledgeEntryId) { this.knowledgeEntryId = knowledgeEntryId; }
    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSnippet() { return snippet; }
    public void setSnippet(String snippet) { this.snippet = snippet; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public int getRelevanceScore() { return relevanceScore; }
    public void setRelevanceScore(int relevanceScore) { this.relevanceScore = relevanceScore; }
}
