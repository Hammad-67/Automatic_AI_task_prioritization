package com.waypoint.scoring;

import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.ReviewStatus;
import com.waypoint.domain.WorkItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RuleBasedPriorityScorer implements PriorityScorer {
    private final Map<String, Double> defaultWeights = new HashMap<>();

    public RuleBasedPriorityScorer() {
        defaultWeights.put("deadline", 0.35);
        defaultWeights.put("businessValue", 0.30);
        defaultWeights.put("stakeholderPriority", 0.15);
        defaultWeights.put("dependencyPressure", 0.15);
        defaultWeights.put("effortFavorability", 0.05);
    }

    public Map<String, Double> getDefaultWeights() {
        return defaultWeights;
    }

    @Override
    public List<PriorityResult> scoreBatch(List<WorkItem> workItems) {
        List<PriorityResult> results = new ArrayList<>();
        for (WorkItem item : workItems) {
            ScoringFeatures features = FeatureExtractor.extractFeatures(item, workItems);
            double score = WeightedSumScoring.score(features, defaultWeights);
            results.add(new PriorityResult(item.getId(), score, 0, WeightedSumScoring.factorBreakdown(features, defaultWeights), "rule", ReviewStatus.PENDING, null));
        }
        results.sort(Comparator.comparingDouble(PriorityResult::getScore).reversed());
        for (int i = 0; i < results.size(); i++) {
            results.get(i).setRank(i + 1);
        }
        return results;
    }
}
