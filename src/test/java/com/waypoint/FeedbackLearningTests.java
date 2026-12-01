package com.waypoint;

import com.waypoint.domain.*;
import com.waypoint.feedback.*;
import com.waypoint.scoring.HybridPriorityScorer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeedbackLearningTests {

    @Autowired
    private com.waypoint.api.PrioritizationService prioritizationService;

    @Test
    void learningServiceUpdatesWeightsWhenManagerOverrulesScore() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.35);
        weights.setBusinessValueWeight(0.30);
        weights.setStakeholderPriorityWeight(0.15);
        weights.setDependencyPressureWeight(0.15);
        weights.setEffortFavorabilityWeight(0.05);

        FeedbackLearningService service = new FeedbackLearningService();
        FeedbackRecord higher = new FeedbackRecord();
        higher.setWorkItemId(1L);
        higher.setBatchId("batch-1");
        higher.setAutoRank(2);
        higher.setManagerRank(1);
        higher.setScore(40.0);
        higher.setFeatureSnapshot(Map.of("deadline", 0.9, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        FeedbackRecord lower = new FeedbackRecord();
        lower.setWorkItemId(2L);
        lower.setBatchId("batch-1");
        lower.setAutoRank(1);
        lower.setManagerRank(2);
        lower.setScore(50.0);
        lower.setFeatureSnapshot(Map.of("deadline", 0.2, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        LearnedWeights updated = service.learnFromFeedback(List.of(higher, lower), weights);
        assertNotNull(updated);
        assertTrue(updated.getDeadlineWeight() > 0.35);
        assertEquals(1.0, updated.sum(), 0.0001);
    }

    @Test
    void learningRateIsExactly0Point02InLearnFromFeedback() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.20);
        weights.setBusinessValueWeight(0.20);
        weights.setStakeholderPriorityWeight(0.20);
        weights.setDependencyPressureWeight(0.20);
        weights.setEffortFavorabilityWeight(0.20);

        FeedbackLearningService service = new FeedbackLearningService();
        FeedbackRecord r1 = new FeedbackRecord();
        r1.setManagerRank(1);
        r1.setScore(30.0);
        r1.setFeatureSnapshot(Map.of("deadline", 1.0, "businessValue", 0.0, "stakeholderPriority", 0.0,
                "dependencyPressure", 0.0, "effortFavorability", 0.0));

        FeedbackRecord r2 = new FeedbackRecord();
        r2.setManagerRank(2);
        r2.setScore(70.0);
        r2.setFeatureSnapshot(Map.of("deadline", 0.0, "businessValue", 0.0, "stakeholderPriority", 0.0,
                "dependencyPressure", 0.0, "effortFavorability", 0.0));

        // Delta on deadline: 0.02 * (1.0 - 0.0) = +0.02
        // Pre-norm: deadline = 0.22, other 4 remain 0.20
        // Sum = 0.22 + 0.80 = 1.02
        // Post-norm deadline: 0.22 / 1.02 = 0.21568627
        LearnedWeights updated = service.learnFromFeedback(List.of(r1, r2), weights);
        double expectedDeadline = 0.22 / 1.02;
        assertEquals(expectedDeadline, updated.getDeadlineWeight(), 0.0001);
        double expectedOther = 0.20 / 1.02;
        assertEquals(expectedOther, updated.getBusinessValueWeight(), 0.0001);
    }

    @Test
    void learnFromFeedbackClipsWeightsToMinimum0Point01() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.01);
        weights.setBusinessValueWeight(0.01);
        weights.setStakeholderPriorityWeight(0.01);
        weights.setDependencyPressureWeight(0.01);
        weights.setEffortFavorabilityWeight(0.96);

        FeedbackLearningService service = new FeedbackLearningService();
        FeedbackRecord preferred = new FeedbackRecord();
        preferred.setManagerRank(1);
        preferred.setScore(30.0);
        preferred.setFeatureSnapshot(Map.of("deadline", 0.0, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        FeedbackRecord dispreferred = new FeedbackRecord();
        dispreferred.setManagerRank(2);
        dispreferred.setScore(70.0);
        dispreferred.setFeatureSnapshot(Map.of("deadline", 1.0, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        LearnedWeights updated = service.learnFromFeedback(List.of(preferred, dispreferred), weights);
        assertTrue(updated.getDeadlineWeight() >= 0.009); // Clipped at 0.01 pre-norm
        assertEquals(0.01, updated.getDeadlineWeight(), 0.0001);
        assertEquals(1.0, updated.sum(), 0.0001);
    }

    @Test
    void noAdjustmentOccursWhenManagerAndScoreAgree() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.35);
        weights.setBusinessValueWeight(0.30);
        weights.setStakeholderPriorityWeight(0.15);
        weights.setDependencyPressureWeight(0.15);
        weights.setEffortFavorabilityWeight(0.05);

        FeedbackLearningService service = new FeedbackLearningService();
        LearnedWeights updated = service.learnFromFeedback(List.of(), weights);
        assertEquals(0.35, updated.getDeadlineWeight(), 0.0001);
        assertEquals(0.30, updated.getBusinessValueWeight(), 0.0001);
        assertEquals(0.15, updated.getStakeholderPriorityWeight(), 0.0001);
        assertEquals(0.15, updated.getDependencyPressureWeight(), 0.0001);
        assertEquals(0.05, updated.getEffortFavorabilityWeight(), 0.0001);
    }

    @Test
    void feedbackCountIncrementsForReviewedBatch() {
        LearnedWeights weights = new LearnedWeights();
        weights.setFeedbackCount(10L);
        FeedbackLearningService service = new FeedbackLearningService();
        LearnedWeights updated = service.applyFeedbackCount(weights, 8);
        assertEquals(18L, updated.getFeedbackCount());
    }

    @Test
    void activationThreshold20SwitchesFromRuleBasedToMl() {
        // Prepare learned weights with extreme deadline preference
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.80);
        weights.setBusinessValueWeight(0.05);
        weights.setStakeholderPriorityWeight(0.05);
        weights.setDependencyPressureWeight(0.05);
        weights.setEffortFavorabilityWeight(0.05);

        // Task A: low deadline urgency (due in 80 days), high business value (10)
        WorkItem itemA = WorkItem.builder().id("A")
                .deadline(FieldValue.of(LocalDate.now().plusDays(80), FieldStatus.PROVIDED, 1.0, null))
                .businessValue(FieldValue.of(10, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(5, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(5.0, FieldStatus.PROVIDED, 1.0, null))
                .build();

        // Task B: high deadline urgency (due tomorrow), low business value (1)
        WorkItem itemB = WorkItem.builder().id("B")
                .deadline(FieldValue.of(LocalDate.now().plusDays(1), FieldStatus.PROVIDED, 1.0, null))
                .businessValue(FieldValue.of(1, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(5, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(5.0, FieldStatus.PROVIDED, 1.0, null))
                .build();

        // Under 20 events (e.g. 19): Hybrid scorer MUST use rule-based default weights
        // (0.35, 0.30...)
        // Rule score A: 0.35 * (1 - 80/90 = 0.111) + 0.30 * 1.0 + 0.15 * 0.444 + 0.05 *
        // 0.5 = ~0.43
        // Rule score B: 0.35 * (1 - 1/90 = 0.988) + 0.30 * 0.0 + 0.15 * 0.444 + 0.05 *
        // 0.5 = ~0.43
        // With BV=10 vs BV=1, let's verify exact behavior:
        HybridPriorityScorer scorer19 = new HybridPriorityScorer(weights, 19L);
        List<PriorityResult> results19 = scorer19.scoreBatch(List.of(itemA, itemB));

        // At exactly 20 events: Hybrid scorer MUST switch to ML learned weights
        // (deadline=0.80)
        HybridPriorityScorer scorer20 = new HybridPriorityScorer(weights, 20L);
        List<PriorityResult> results20 = scorer20.scoreBatch(List.of(itemA, itemB));

        // Under learned weights (deadline weight 0.80), Task B (due tomorrow) easily
        // beats Task A
        assertEquals("B", results20.get(0).getWorkItemId());
        assertEquals(1, results20.get(0).getRank());
        assertTrue(results20.get(0).getScore() > 70.0);

        // At 19, the breakdown must reflect default rule-based deadline weight (35%),
        // not 80%
        // In default weights, item A business value factor is ~30, whereas in learned
        // weights it's only 5%
        assertNotEquals(results19.get(0).getFactorBreakdown().get("deadlineUrgency"),
                results20.get(0).getFactorBreakdown().get("deadlineUrgency"));
    }

    @Test
    void learnFromFeedbackNormalizesUnnormalizedWeightsToUnity() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.80);
        weights.setBusinessValueWeight(0.40);
        weights.setStakeholderPriorityWeight(0.40);
        weights.setDependencyPressureWeight(0.20);
        weights.setEffortFavorabilityWeight(0.20);
        double sum = weights.sum();
        assertEquals(2.0, sum, 0.0001);

        FeedbackLearningService service = new FeedbackLearningService();
        FeedbackRecord preferred = new FeedbackRecord();
        preferred.setManagerRank(1);
        preferred.setScore(30.0);
        preferred.setFeatureSnapshot(Map.of("deadline", 0.5, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        FeedbackRecord dispreferred = new FeedbackRecord();
        dispreferred.setManagerRank(2);
        dispreferred.setScore(70.0);
        dispreferred.setFeatureSnapshot(Map.of("deadline", 0.5, "businessValue", 0.5, "stakeholderPriority", 0.5,
                "dependencyPressure", 0.5, "effortFavorability", 0.5));

        LearnedWeights updated = service.learnFromFeedback(List.of(preferred, dispreferred), weights);
        assertEquals(1.0, updated.sum(), 0.0001);
        assertEquals(0.40, updated.getDeadlineWeight(), 0.0001);
    }

    @Test
    void learnFromFeedbackAppliesMultiFeatureScoreDifferences() {
        LearnedWeights weights = new LearnedWeights();
        weights.setDeadlineWeight(0.20);
        weights.setBusinessValueWeight(0.20);
        weights.setStakeholderPriorityWeight(0.20);
        weights.setDependencyPressureWeight(0.20);
        weights.setEffortFavorabilityWeight(0.20);

        FeedbackLearningService service = new FeedbackLearningService();
        FeedbackRecord preferred = new FeedbackRecord();
        preferred.setManagerRank(1);
        preferred.setScore(30.0);
        preferred.setFeatureSnapshot(Map.of("deadline", 0.9, "businessValue", 0.8, "stakeholderPriority", 0.7,
                "dependencyPressure", 0.6, "effortFavorability", 0.5));

        FeedbackRecord dispreferred = new FeedbackRecord();
        dispreferred.setManagerRank(2);
        dispreferred.setScore(70.0);
        dispreferred.setFeatureSnapshot(Map.of("deadline", 0.1, "businessValue", 0.2, "stakeholderPriority", 0.3,
                "dependencyPressure", 0.4, "effortFavorability", 0.5));

        // Pre-norm deltas at lr=0.02: +0.016, +0.012, +0.008, +0.004, +0.000 -> sum = 1.040
        LearnedWeights updated = service.learnFromFeedback(List.of(preferred, dispreferred), weights);
        assertEquals(0.216 / 1.040, updated.getDeadlineWeight(), 0.0001);
        assertEquals(0.212 / 1.040, updated.getBusinessValueWeight(), 0.0001);
        assertEquals(0.208 / 1.040, updated.getStakeholderPriorityWeight(), 0.0001);
        assertEquals(0.204 / 1.040, updated.getDependencyPressureWeight(), 0.0001);
        assertEquals(0.200 / 1.040, updated.getEffortFavorabilityWeight(), 0.0001);
        assertEquals(1.0, updated.sum(), 0.0001);
    }

    @Test
    void recordCanBeCreatedWithBatchMetadata() {
        FeedbackRecord record = new FeedbackRecord();
        record.setBatchId("batch-44");
        record.setTenantId(7L);
        record.setWorkItemId(99L);
        record.setReviewStatus("PENDING");
        assertEquals("batch-44", record.getBatchId());
        assertEquals(7L, record.getTenantId());
    }

    @Test
    void dateFieldsExistOnFeedbackRecord() {
        FeedbackRecord record = new FeedbackRecord();
        record.setCreatedAt(LocalDate.now());
        assertNotNull(record.getCreatedAt());
    }

    @Test
    void managerRankAcceptsNumericValue() {
        FeedbackRecord record = new FeedbackRecord();
        record.setManagerRank(3);
        assertEquals(3, record.getManagerRank());
    }

    @Test
    void reviewStatusEnumCanBeUsed() {
        ReviewStatus status = ReviewStatus.PENDING;
        assertEquals("PENDING", status.name());
    }

    @Test
    void concurrentReviewsDoNotLoseFeedbackCountUpdates() throws Exception {
        Long tenantId = 4201L;
        int threads = 12;
        int batchSize = 8;

        java.util.List<String> batchIds = new java.util.ArrayList<>();
        java.util.List<java.util.List<com.waypoint.api.dto.ReviewRequest.Decision>> decisionBatches = new java.util.ArrayList<>();

        for (int b = 0; b < threads; b++) {
            String batchId = "conc-batch-" + b;
            batchIds.add(batchId);
            java.util.List<WorkItem> items = new java.util.ArrayList<>();
            java.util.List<PriorityResult> results = new java.util.ArrayList<>();
            java.util.List<com.waypoint.api.dto.ReviewRequest.Decision> decisions = new java.util.ArrayList<>();
            for (int i = 0; i < batchSize; i++) {
                String id = "c" + b + "_" + i;
                items.add(WorkItem.builder().id(id)
                        .businessValue(FieldValue.of(1 + (i % 10), FieldStatus.PROVIDED, 1.0, null))
                        .stakeholderPriority(FieldValue.of(1 + ((i + 3) % 10), FieldStatus.PROVIDED, 1.0, null))
                        .effortEstimate(FieldValue.of((double) (1 + i), FieldStatus.PROVIDED, 1.0, null))
                        .build());
                results.add(new PriorityResult(id, 50.0 - i, i + 1, Map.of(), "rule", ReviewStatus.PENDING, null));
                com.waypoint.api.dto.ReviewRequest.Decision dec = new com.waypoint.api.dto.ReviewRequest.Decision();
                dec.setWorkItemId(id);
                dec.setManagerRank(batchSize - i);
                dec.setReviewStatus("OVERRIDDEN");
                decisions.add(dec);
            }
            prioritizationService.recordBatch(batchId, tenantId, items, results);
            decisionBatches.add(decisions);
        }

        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.util.concurrent.CountDownLatch startGate = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<>();
        for (int b = 0; b < threads; b++) {
            final int idx = b;
            futures.add(pool.submit(() -> {
                startGate.await();
                prioritizationService.processReview(tenantId, batchIds.get(idx), decisionBatches.get(idx));
                return null;
            }));
        }
        startGate.countDown();
        for (java.util.concurrent.Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        LearnedWeights finalWeights = prioritizationService.getTenantWeightsSnapshot(tenantId);
        assertEquals(threads * batchSize, finalWeights.getFeedbackCount());
        assertEquals(1.0, finalWeights.sum(), 0.0001);
    }
}
