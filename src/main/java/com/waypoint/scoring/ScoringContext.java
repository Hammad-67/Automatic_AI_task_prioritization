package com.waypoint.scoring;

import java.util.List;
import java.util.Map;

public class ScoringContext {
    private String scoringMethod;
    private List<Double> weights;
    private Map<String, Object> raw;

    public ScoringContext() {}

    public ScoringContext(String scoringMethod, List<Double> weights, Map<String, Object> raw) {
        this.scoringMethod = scoringMethod;
        this.weights = weights;
        this.raw = raw;
    }

    public String getScoringMethod() { return scoringMethod; }
    public void setScoringMethod(String scoringMethod) { this.scoringMethod = scoringMethod; }
    public List<Double> getWeights() { return weights; }
    public void setWeights(List<Double> weights) { this.weights = weights; }
    public Map<String, Object> getRaw() { return raw; }
    public void setRaw(Map<String, Object> raw) { this.raw = raw; }
}
