package com.waypoint.domain;

import java.util.HashMap;
import java.util.Map;

public class PriorityResult {
    public Object workItemId;
    public double score;
    public int rank;
    private Map<String, Double> factorBreakdown = new HashMap<>();
    private String scoringMethod;
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;
    private Integer managerAdjustedRank;

    public PriorityResult() {}

    public PriorityResult(Object workItemId, double score, int rank, Map<String, Double> factorBreakdown, String scoringMethod, ReviewStatus reviewStatus, Integer managerAdjustedRank) {
        this.workItemId = workItemId;
        this.score = score;
        this.rank = rank;
        this.factorBreakdown = factorBreakdown;
        this.scoringMethod = scoringMethod;
        this.reviewStatus = reviewStatus;
        this.managerAdjustedRank = managerAdjustedRank;
    }

    public Object getWorkItemId() { return workItemId; }
    public void setWorkItemId(Object workItemId) { this.workItemId = workItemId; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public int getRank() { return rank; }
    public void setRank(int rank) { this.rank = rank; }
    public Map<String, Double> getFactorBreakdown() { return factorBreakdown; }
    public void setFactorBreakdown(Map<String, Double> factorBreakdown) { this.factorBreakdown = factorBreakdown; }
    public String getScoringMethod() { return scoringMethod; }
    public void setScoringMethod(String scoringMethod) { this.scoringMethod = scoringMethod; }
    public ReviewStatus getReviewStatus() { return reviewStatus; }
    public void setReviewStatus(ReviewStatus reviewStatus) { this.reviewStatus = reviewStatus; }
    public Integer getManagerAdjustedRank() { return managerAdjustedRank; }
    public void setManagerAdjustedRank(Integer managerAdjustedRank) { this.managerAdjustedRank = managerAdjustedRank; }
}
