package com.waypoint;

import com.waypoint.domain.*;
import com.waypoint.feedback.LearnedWeights;
import com.waypoint.scoring.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScoringEngineTests {

    @Test
    void deadlineUrgencyOverdueScoresFullPriority() {
        WorkItem item = WorkItem.builder().id(1L).title("Late task").status(WorkItemStatus.TODO)
                .deadline(FieldValue.of(LocalDate.now().minusDays(2), FieldStatus.PROVIDED, 1.0, null)).build();
        double urgency = FeatureExtractor.deadlineUrgency(item, List.of(item));
        assertEquals(1.0, urgency, 0.0001);
    }

    @Test
    void deadlineUrgency45DaysScoresHalfPriority() {
        WorkItem item = WorkItem.builder().id(1L).title("45 days task").status(WorkItemStatus.TODO)
                .deadline(FieldValue.of(LocalDate.now().plusDays(45), FieldStatus.PROVIDED, 1.0, null)).build();
        double urgency = FeatureExtractor.deadlineUrgency(item, List.of(item));
        assertEquals(0.5, urgency, 0.02);
    }

    @Test
    void deadlineUrgencyFarFutureScoresLowerBound() {
        WorkItem item = WorkItem.builder().id(1L).title("1 year task").status(WorkItemStatus.TODO)
                .deadline(FieldValue.of(LocalDate.now().plusDays(365), FieldStatus.PROVIDED, 1.0, null)).build();
        double urgency = FeatureExtractor.deadlineUrgency(item, List.of(item));
        assertEquals(0.05, urgency, 0.0001);
    }

    @Test
    void missingDeadlineUsesDefaultNonZeroValue() {
        WorkItem item = WorkItem.builder().id(1L).title("No deadline").status(WorkItemStatus.TODO)
                .deadline(FieldValue.missing()).build();
        double urgency = FeatureExtractor.deadlineUrgency(item, List.of(item));
        assertEquals(0.2, urgency, 0.0001);
    }

    @Test
    void businessValueNormalizationMapsScale() {
        double normalized = FeatureExtractor.normalizeBusinessValue(8);
        assertEquals(0.7777777, normalized, 0.0001);
        assertEquals(0.0, FeatureExtractor.normalizeBusinessValue(1), 0.0001);
        assertEquals(1.0, FeatureExtractor.normalizeBusinessValue(10), 0.0001);
    }

    @Test
    void dependencyPressureUsesBatchMaximum() {
        WorkItem first = WorkItem.builder().id(1L).blockingCount(2).build();
        WorkItem second = WorkItem.builder().id(2L).blockingCount(6).build();
        double pressure = FeatureExtractor.dependencyPressure(first, List.of(first, second));
        assertEquals(0.3333333, pressure, 0.0001);
    }

    @Test
    void effortFavorabilityRewardsLowerEffort() {
        WorkItem first = WorkItem.builder().id(1L).effortEstimate(FieldValue.of(10, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem second = WorkItem.builder().id(2L).effortEstimate(FieldValue.of(5, FieldStatus.PROVIDED, 1.0, null)).build();
        double value = FeatureExtractor.effortFavorability(second, List.of(first, second));
        assertEquals(0.5, value, 0.0001);
    }

    @Test
    void ruleBasedScorerRanksHigherValueTasksFirst() {
        WorkItem low = WorkItem.builder().id(1L).title("Low").businessValue(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).deadline(FieldValue.of(LocalDate.now().plusDays(40), FieldStatus.PROVIDED, 1.0, null)).
                blockingCount(1).effortEstimate(FieldValue.of(5, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem high = WorkItem.builder().id(2L).title("High").businessValue(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).deadline(FieldValue.of(LocalDate.now().plusDays(10), FieldStatus.PROVIDED, 1.0, null)).
                blockingCount(3).effortEstimate(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).build();

        RuleBasedPriorityScorer scorer = new RuleBasedPriorityScorer();
        List<PriorityResult> results = scorer.scoreBatch(List.of(low, high));
        assertEquals(2L, results.get(0).workItemId);
        assertEquals(1, results.get(0).rank);
    }

    @Test
    void hybridScorerUsesRuleWeightsBeforeFeedbackThreshold() {
        WorkItem a = WorkItem.builder().id(10L).title("Task A").businessValue(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(30), FieldStatus.PROVIDED, 1.0, null)).blockingCount(1).effortEstimate(FieldValue.of(11, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem b = WorkItem.builder().id(11L).title("Task B").businessValue(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(5), FieldStatus.PROVIDED, 1.0, null)).blockingCount(5).effortEstimate(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null)).build();

        HybridPriorityScorer scorer = new HybridPriorityScorer(new LearnedWeights(), 5L);
        List<PriorityResult> results = scorer.scoreBatch(List.of(a, b));
        assertEquals(11L, results.get(0).workItemId);
    }

    @Test
    void hybridScorerUsesMlWhenFeedbackThresholdReached() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.60);
        weights.setBusinessValueWeight(0.10);
        weights.setStakeholderPriorityWeight(0.10);
        weights.setDependencyPressureWeight(0.10);
        weights.setEffortFavorabilityWeight(0.10);
        HybridPriorityScorer scorer = new HybridPriorityScorer(weights, 20L);

        WorkItem a = WorkItem.builder().id(1L).title("A").businessValue(FieldValue.of(10, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(10, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(100), FieldStatus.PROVIDED, 1.0, null)).blockingCount(1).effortEstimate(FieldValue.of(10, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem b = WorkItem.builder().id(2L).title("B").businessValue(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(1), FieldStatus.PROVIDED, 1.0, null)).blockingCount(5).effortEstimate(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).build();

        List<PriorityResult> results = scorer.scoreBatch(List.of(a, b));
        assertEquals(2L, results.get(0).workItemId);
    }

    @Test
    void weightedSumUsesConfiguredWeights() {
        ScoringFeatures features = new ScoringFeatures(0.9, 0.8, 0.7, 0.6, 0.5);
        Map<String, Double> weights = Map.of("deadline", 0.4, "businessValue", 0.3, "stakeholderPriority", 0.1, "dependencyPressure", 0.1, "effortFavorability", 0.1);
        double score = WeightedSumScoring.score(features, weights);
        assertEquals(78.0, score, 0.1);
    }

    @Test
    void featureExtractorNormalizesDeadlineBeyondHorizonToLowerBound() {
        WorkItem item = WorkItem.builder().id(1L).deadline(FieldValue.of(LocalDate.now().plusDays(200), FieldStatus.PROVIDED, 1.0, null)).build();
        List<WorkItem> batch = new ArrayList<>();
        batch.add(item);
        double deadline = FeatureExtractor.deadlineUrgency(item, batch);
        assertTrue(deadline >= 0.05);
        assertTrue(deadline <= 0.2);
    }

    @Test
    void scoreSortsDescendingAndAssignsRanks() {
        WorkItem a = WorkItem.builder().id(1L).title("A").businessValue(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(8, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(5), FieldStatus.PROVIDED, 1.0, null)).blockingCount(4).effortEstimate(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem b = WorkItem.builder().id(2L).title("B").businessValue(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null)).
                deadline(FieldValue.of(LocalDate.now().plusDays(14), FieldStatus.PROVIDED, 1.0, null)).blockingCount(1).effortEstimate(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).build();
        RuleBasedPriorityScorer scorer = new RuleBasedPriorityScorer();
        List<PriorityResult> results = scorer.scoreBatch(List.of(a, b));
        assertEquals(List.of(1, 2), List.of(results.get(0).rank, results.get(1).rank));
    }

    @Test
    void ruleBasedScorerDefaultWeightsAndExactHandCalculatedScores() {
        RuleBasedPriorityScorer scorer = new RuleBasedPriorityScorer();
        assertEquals(0.35, scorer.getDefaultWeights().get("deadline"), 0.0001);
        assertEquals(0.30, scorer.getDefaultWeights().get("businessValue"), 0.0001);
        assertEquals(0.15, scorer.getDefaultWeights().get("stakeholderPriority"), 0.0001);
        assertEquals(0.15, scorer.getDefaultWeights().get("dependencyPressure"), 0.0001);
        assertEquals(0.05, scorer.getDefaultWeights().get("effortFavorability"), 0.0001);

        WorkItem itemA = WorkItem.builder().id("sA")
                .businessValue(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(3.0, FieldStatus.PROVIDED, 1.0, null))
                .build();
        WorkItem itemB = WorkItem.builder().id("sB")
                .businessValue(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(3.0, FieldStatus.PROVIDED, 1.0, null))
                .build();

        List<PriorityResult> results = scorer.scoreBatch(List.of(itemA, itemB));
        PriorityResult resA = results.stream().filter(r -> "sA".equals(r.getWorkItemId())).findFirst().orElseThrow();
        PriorityResult resB = results.stream().filter(r -> "sB".equals(r.getWorkItemId())).findFirst().orElseThrow();

        assertEquals(47.0, resA.getScore(), 0.06);
        assertEquals(17.0, resB.getScore(), 0.06);
        assertEquals(1, resA.getRank());
        assertEquals(2, resB.getRank());
        assertEquals(7.0, resA.getFactorBreakdown().get("deadlineUrgency"), 0.06);
        assertEquals(26.67, resA.getFactorBreakdown().get("businessValue"), 0.06);
        assertEquals(13.33, resA.getFactorBreakdown().get("stakeholderPriority"), 0.06);
    }

    @Test
    void outOfBoundsInputsAreClampedSoScoresRemainBoundedInZeroToHundred() {
        WorkItem extremeHigh = WorkItem.builder().id("extremeHigh")
                .deadline(FieldValue.of(LocalDate.now().minusDays(5), FieldStatus.PROVIDED, 1.0, null))
                .businessValue(FieldValue.of(1000, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(1000, FieldStatus.PROVIDED, 1.0, null))
                .blockingCount(100)
                .effortEstimate(FieldValue.of(-3.0, FieldStatus.PROVIDED, 1.0, null))
                .build();
        WorkItem extremeLow = WorkItem.builder().id("extremeLow")
                .deadline(FieldValue.of(LocalDate.now().plusDays(365), FieldStatus.PROVIDED, 1.0, null))
                .businessValue(FieldValue.of(-50, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(-50, FieldStatus.PROVIDED, 1.0, null))
                .blockingCount(-4)
                .effortEstimate(FieldValue.of(1e12, FieldStatus.PROVIDED, 1.0, null))
                .build();

        RuleBasedPriorityScorer scorer = new RuleBasedPriorityScorer();
        List<PriorityResult> results = scorer.scoreBatch(List.of(extremeHigh, extremeLow));
        for (PriorityResult res : results) {
            assertTrue(Double.isFinite(res.getScore()), "score must be finite");
            assertTrue(res.getScore() >= 0.0 && res.getScore() <= 100.0,
                    "score out of [0, 100]: " + res.getScore());
        }
    }
}
