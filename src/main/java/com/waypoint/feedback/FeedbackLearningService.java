package com.waypoint.feedback;

import java.util.Arrays;
import java.util.List;

public class FeedbackLearningService {

    public LearnedWeights learnFromFeedback(List<FeedbackRecord> feedbackRecords, LearnedWeights currentWeights) {
        if (currentWeights == null) {
            currentWeights = new LearnedWeights();
        }
        if (feedbackRecords == null || feedbackRecords.size() < 2) {
            return currentWeights;
        }

        double[] weights = currentWeights.asArray();
        double lr = 0.02;

        for (int i = 0; i < feedbackRecords.size(); i++) {
            for (int j = i + 1; j < feedbackRecords.size(); j++) {
                FeedbackRecord r1 = feedbackRecords.get(i);
                FeedbackRecord r2 = feedbackRecords.get(j);
                if (r1.getManagerRank() == null || r2.getManagerRank() == null) continue;
                if (r1.getScore() == null || r2.getScore() == null) continue;

                FeedbackRecord preferred = null;
                FeedbackRecord dispreferred = null;

                if (r1.getManagerRank() < r2.getManagerRank() && r1.getScore() < r2.getScore()) {
                    preferred = r1;
                    dispreferred = r2;
                } else if (r2.getManagerRank() < r1.getManagerRank() && r2.getScore() < r1.getScore()) {
                    preferred = r2;
                    dispreferred = r1;
                }

                if (preferred != null) {
                    double[] prefFeats = featureVector(preferred);
                    double[] disprefFeats = featureVector(dispreferred);
                    for (int k = 0; k < 5; k++) {
                        weights[k] += lr * (prefFeats[k] - disprefFeats[k]);
                        weights[k] = Math.max(0.01, weights[k]);
                    }
                }
            }
        }
        return normalizeWeights(weights, currentWeights);
    }

    public LearnedWeights applyPairwiseAdjustment(LearnedWeights weights, double[] higherFeatures, double[] lowerFeatures) {
        if (weights == null) weights = new LearnedWeights();
        double[] updated = weights.asArray();
        for (int i = 0; i < updated.length; i++) {
            updated[i] = Math.max(0.01, updated[i] + 0.01 * (higherFeatures[i] - lowerFeatures[i]));
        }
        return normalizeWeights(updated, weights);
    }

    public LearnedWeights applyFeedbackCount(LearnedWeights weights, int count) {
        if (weights == null) weights = new LearnedWeights();
        weights.setFeedbackCount((weights.getFeedbackCount() == null ? 0L : weights.getFeedbackCount()) + count);
        return weights;
    }

    public double[] updateVector(double[] current, double[] higherFeatures, double[] lowerFeatures) {
        double[] updated = current.clone();
        for (int i = 0; i < updated.length; i++) {
            updated[i] = Math.max(0.01, updated[i] + 0.01 * (higherFeatures[i] - lowerFeatures[i]));
        }
        return updated;
    }

    private double[] featureVector(FeedbackRecord record) {
        if (record.getFeatureSnapshot() == null || record.getFeatureSnapshot().isEmpty()) {
            return new double[] {0.5, 0.5, 0.5, 0.5, 0.5};
        }
        return new double[] {
                record.getFeatureSnapshot().getOrDefault("deadline", 0.5),
                record.getFeatureSnapshot().getOrDefault("businessValue", 0.5),
                record.getFeatureSnapshot().getOrDefault("stakeholderPriority", 0.5),
                record.getFeatureSnapshot().getOrDefault("dependencyPressure", 0.5),
                record.getFeatureSnapshot().getOrDefault("effortFavorability", 0.5)
        };
    }

    private LearnedWeights normalizeWeights(double[] values, LearnedWeights target) {
        LearnedWeights result = target == null ? new LearnedWeights() : target;
        double[] clipped = Arrays.stream(values)
                .map(v -> Math.max(0.01, v))
                .toArray();
        double total = Arrays.stream(clipped).sum();
        if (total <= 0.0) return result;
        result.setDeadlineWeight(clipped[0] / total);
        result.setBusinessValueWeight(clipped[1] / total);
        result.setStakeholderPriorityWeight(clipped[2] / total);
        result.setDependencyPressureWeight(clipped[3] / total);
        result.setEffortFavorabilityWeight(clipped[4] / total);
        return result;
    }
}
