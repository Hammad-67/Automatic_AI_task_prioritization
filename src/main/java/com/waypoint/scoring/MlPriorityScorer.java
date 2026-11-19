package com.waypoint.scoring;

import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.ReviewStatus;
import com.waypoint.domain.WorkItem;
import com.waypoint.feedback.LearnedWeights;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MlPriorityScorer implements PriorityScorer {
    private final LearnedWeights learnedWeights;

    public MlPriorityScorer(LearnedWeights learnedWeights) {
        this.learnedWeights = learnedWeights == null ? new LearnedWeights() : learnedWeights;
    }

    public Map<String, Double> getWeights() {
        Map<String, Double> weights = new HashMap<>();
        weights.put("deadline", this.learnedWeights.getDeadlineWeight());
        weights.put("businessValue", this.learnedWeights.getBusinessValueWeight());
        weights.put("stakeholderPriority", this.learnedWeights.getStakeholderPriorityWeight());
        weights.put("dependencyPressure", this.learnedWeights.getDependencyPressureWeight());
        weights.put("effortFavorability", this.learnedWeights.getEffortFavorabilityWeight());
        return weights;
    }

    @Override
    public List<PriorityResult> scoreBatch(List<WorkItem> workItems) {
        List<PriorityResult> results = new ArrayList<>();
        for (WorkItem item : workItems) {
            ScoringFeatures features = FeatureExtractor.extractFeatures(item, workItems);
            double score = WeightedSumScoring.score(features, getWeights());
            results.add(new PriorityResult(item.getId(), score, 0, WeightedSumScoring.factorBreakdown(features, getWeights()), "ml", ReviewStatus.PENDING, null));
        }
        results.sort(Comparator.comparingDouble(PriorityResult::getScore).reversed());
        for (int i = 0; i < results.size(); i++) {
            results.get(i).setRank(i + 1);
        }
        return results;
    }
}
