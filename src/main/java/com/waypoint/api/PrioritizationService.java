package com.waypoint.api;

import com.waypoint.api.dto.ReviewRequest;
import com.waypoint.connector.PmoConnector;
import com.waypoint.domain.*;
import com.waypoint.feedback.FeedbackLearningService;
import com.waypoint.feedback.FeedbackRecord;
import com.waypoint.feedback.LearnedWeights;
import com.waypoint.inference.MissingFieldInferenceService;
import com.waypoint.scoring.FeatureExtractor;
import com.waypoint.scoring.HybridPriorityScorer;
import com.waypoint.scoring.PriorityScorer;
import com.waypoint.scoring.RuleBasedPriorityScorer;
import com.waypoint.scoring.ScoringFeatures;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PrioritizationService {
    private final List<PmoConnector> connectors;
    private final MissingFieldInferenceService inferenceService = new MissingFieldInferenceService();
    private final FeedbackLearningService feedbackLearningService = new FeedbackLearningService();
    private final Map<Long, LearnedWeights> tenantWeights = new ConcurrentHashMap<>();
    private final Map<String, List<FeedbackRecord>> batchRecords = new ConcurrentHashMap<>();

    public PrioritizationService(List<PmoConnector> connectors) {
        this.connectors = connectors;
    }

    public LearnedWeights getTenantWeights(Long tenantId) {
        return tenantWeights.computeIfAbsent(tenantId, id -> {
            LearnedWeights lw = new LearnedWeights();
            lw.setTenantId(id);
            return lw;
        });
    }

    public LearnedWeights getTenantWeightsSnapshot(Long tenantId) {
        LearnedWeights live = getTenantWeights(tenantId);
        synchronized (live) {
            LearnedWeights copy = new LearnedWeights();
            copy.setTenantId(live.getTenantId());
            copy.setFeedbackCount(live.getFeedbackCount());
            copy.fromArray(live.asArray());
            return copy;
        }
    }

    public List<WorkItem> fetchItems(Long tenantId, String sourceSystem) {
        if (sourceSystem != null && !sourceSystem.isBlank()) {
            for (PmoConnector connector : connectors) {
                if (connector.systemKey().equalsIgnoreCase(sourceSystem)) {
                    return connector.fetchWorkItems(tenantId);
                }
            }
        }
        return new ArrayList<>();
    }

    public List<WorkItem> inferMissingFields(List<WorkItem> items, Long tenantId) {
        List<WorkItem> enriched = new ArrayList<>();
        for (WorkItem item : items) {
            if (item == null) continue;
            WorkItem resolved = inferenceService.inferMissingFields(item, items);
            resolved.setTenantId(tenantId);
            enriched.add(resolved);
        }
        return enriched;
    }

    public List<WorkItem> inferAndScore(List<WorkItem> items, Long tenantId, LearnedWeights learnedWeights) {
        List<WorkItem> enriched = inferMissingFields(items, tenantId);
        PriorityScorer scorer = learnedWeights != null && learnedWeights.getFeedbackCount() != null
                && learnedWeights.getFeedbackCount() >= 20
                        ? new HybridPriorityScorer(learnedWeights, learnedWeights.getFeedbackCount())
                        : new RuleBasedPriorityScorer();
        scorer.scoreBatch(enriched);
        return enriched;
    }

    public void recordBatch(String batchId, Long tenantId, List<WorkItem> items, List<PriorityResult> results) {
        Map<String, PriorityResult> resultMap = new HashMap<>();
        for (PriorityResult pr : results) {
            resultMap.put(String.valueOf(pr.getWorkItemId()), pr);
        }
        List<FeedbackRecord> records = new ArrayList<>();
        for (WorkItem item : items) {
            PriorityResult result = resultMap.get(String.valueOf(item.getId()));
            FeedbackRecord record = new FeedbackRecord();
            record.setTenantId(tenantId);
            record.setBatchId(batchId);
            record.setWorkItemId(item.getId());
            if (result != null) {
                record.setAutoRank(result.getRank());
                record.setScore(result.getScore());
            }
            record.setReviewStatus("PENDING");

            ScoringFeatures features = FeatureExtractor.extractFeatures(item, items);
            Map<String, Double> snapshot = new HashMap<>();
            snapshot.put("deadline", features.getDeadlineUrgency());
            snapshot.put("businessValue", features.getBusinessValue());
            snapshot.put("stakeholderPriority", features.getStakeholderPriority());
            snapshot.put("dependencyPressure", features.getDependencyPressure());
            snapshot.put("effortFavorability", features.getEffortFavorability());
            record.setFeatureSnapshot(snapshot);
            records.add(record);
        }
        batchRecords.put(batchId, records);
    }

    public void processReview(Long tenantId, String batchId, List<ReviewRequest.Decision> decisions) {
        List<FeedbackRecord> records = batchRecords.get(batchId);
        if (records == null || decisions == null)
            return;
        Map<String, ReviewRequest.Decision> decisionMap = new HashMap<>();
        for (ReviewRequest.Decision d : decisions) {
            decisionMap.put(String.valueOf(d.getWorkItemId()), d);
        }
        for (FeedbackRecord r : records) {
            ReviewRequest.Decision d = decisionMap.get(String.valueOf(r.getWorkItemId()));
            if (d != null) {
                r.setManagerRank(d.getManagerRank());
                r.setReviewStatus(d.getReviewStatus());
                applyCorrectedFields(r, d.getCorrectedFields());
            }
        }
        LearnedWeights weights = getTenantWeights(tenantId);
        synchronized (weights) {
            feedbackLearningService.learnFromFeedback(records, weights);
            feedbackLearningService.applyFeedbackCount(weights, decisions.size());
        }
    }

    public List<FeedbackRecord> createFeedbackRecords(String batchId, Long tenantId, List<WorkItem> items,
            List<com.waypoint.domain.PriorityResult> results) {
        recordBatch(batchId, tenantId, items, results);
        return batchRecords.getOrDefault(batchId, new ArrayList<>());
    }

    public void learnReviewBatch(List<FeedbackRecord> records, LearnedWeights weights) {
        feedbackLearningService.learnFromFeedback(records, weights);
    }

    private void applyCorrectedFields(FeedbackRecord record, Map<String, Object> correctedFields) {
        if (record == null || correctedFields == null || correctedFields.isEmpty()) {
            return;
        }
        Map<String, Double> snapshot = record.getFeatureSnapshot();
        if (snapshot == null) {
            snapshot = new HashMap<>();
            record.setFeatureSnapshot(snapshot);
        }
        if (correctedFields.get("businessValue") instanceof Number bv) {
            snapshot.put("businessValue", FeatureExtractor.normalizeBusinessValue(bv.intValue()));
        }
        if (correctedFields.get("stakeholderPriority") instanceof Number sp) {
            snapshot.put("stakeholderPriority", FeatureExtractor.normalizeBusinessValue(sp.intValue()));
        }
        if (correctedFields.get("deadline") instanceof String dateStr && !dateStr.isBlank()) {
            try {
                java.time.LocalDate due = java.time.LocalDate.parse(dateStr);
                long days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), due);
                double urg = days <= 0 ? 1.0 : (days >= 90 ? 0.05 : 1.0 - (days / 90.0));
                snapshot.put("deadline", urg);
            } catch (Exception ignored) {
            }
        }
    }
}
