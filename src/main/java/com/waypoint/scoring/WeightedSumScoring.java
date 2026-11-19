package com.waypoint.scoring;

import java.util.HashMap;
import java.util.Map;

public class WeightedSumScoring {

    public static double score(ScoringFeatures features, Map<String, Double> weights) {
        double deadline = features.getDeadlineUrgency() * weights.getOrDefault("deadline", 0.35);
        double business = features.getBusinessValue() * weights.getOrDefault("businessValue", 0.30);
        double stakeholder = features.getStakeholderPriority() * weights.getOrDefault("stakeholderPriority", 0.15);
        double dependency = features.getDependencyPressure() * weights.getOrDefault("dependencyPressure", 0.15);
        double effort = features.getEffortFavorability() * weights.getOrDefault("effortFavorability", 0.05);
        return (deadline + business + stakeholder + dependency + effort) * 100.0;
    }

    public static Map<String, Double> factorBreakdown(ScoringFeatures features, Map<String, Double> weights) {
        Map<String, Double> breakdown = new HashMap<>();
        breakdown.put("deadlineUrgency", features.getDeadlineUrgency() * weights.getOrDefault("deadline", 0.35) * 100.0);
        breakdown.put("businessValue", features.getBusinessValue() * weights.getOrDefault("businessValue", 0.30) * 100.0);
        breakdown.put("stakeholderPriority", features.getStakeholderPriority() * weights.getOrDefault("stakeholderPriority", 0.15) * 100.0);
        breakdown.put("dependencyPressure", features.getDependencyPressure() * weights.getOrDefault("dependencyPressure", 0.15) * 100.0);
        breakdown.put("effortFavorability", features.getEffortFavorability() * weights.getOrDefault("effortFavorability", 0.05) * 100.0);
        return breakdown;
    }
}
