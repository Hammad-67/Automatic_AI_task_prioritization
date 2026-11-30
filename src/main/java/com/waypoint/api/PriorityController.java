package com.waypoint.api;

import com.waypoint.api.dto.PrioritizeRequest;
import com.waypoint.api.dto.PrioritizeResponse;
import com.waypoint.api.dto.ReviewRequest;
import com.waypoint.api.dto.ReviewResponse;
import com.waypoint.connector.ConnectorRegistry;
import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.WorkItem;
import com.waypoint.feedback.LearnedWeights;
import com.waypoint.scoring.MlPriorityScorer;
import com.waypoint.scoring.PriorityScorer;
import com.waypoint.scoring.RuleBasedPriorityScorer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class PriorityController {
    private final PrioritizationService prioritizationService;
    private final ConnectorRegistry connectorRegistry;

    public PriorityController(PrioritizationService prioritizationService, ConnectorRegistry connectorRegistry) {
        this.prioritizationService = prioritizationService;
        this.connectorRegistry = connectorRegistry;
    }

    @PostMapping("/prioritize")
    public ResponseEntity<PrioritizeResponse> prioritize(@RequestBody PrioritizeRequest request, HttpServletRequest httpRequest) {
        Long tenantId = request.getTenantId();
        Object authTenant = httpRequest.getAttribute("tenantId");
        if (authTenant != null && !authTenant.toString().equals(String.valueOf(tenantId))) {
            return ResponseEntity.status(403).build();
        }
        List<WorkItem> items = request.getItems();
        if (request.getSourceSystem() != null && !request.getSourceSystem().isBlank()) {
            items = prioritizationService.fetchItems(tenantId, request.getSourceSystem());
        }
        if (items == null || items.isEmpty()) {
            PrioritizeResponse emptyResponse = new PrioritizeResponse();
            emptyResponse.setBatchId(UUID.randomUUID().toString());
            emptyResponse.setTenantId(tenantId);
            emptyResponse.setScoringMethod("rule");
            emptyResponse.setItems(new ArrayList<>());
            return ResponseEntity.ok(emptyResponse);
        }
        if (items.stream().anyMatch(Objects::isNull)) {
            return ResponseEntity.badRequest().build();
        }
        if (!hasValidRanges(items)) {
            return ResponseEntity.badRequest().build();
        }

        LearnedWeights learnedWeights = prioritizationService.getTenantWeightsSnapshot(tenantId);
        List<WorkItem> enriched = prioritizationService.inferMissingFields(items, tenantId);

        boolean useMl = learnedWeights != null && learnedWeights.getFeedbackCount() != null && learnedWeights.getFeedbackCount() >= 20;
        PriorityScorer scorer = useMl ? new MlPriorityScorer(learnedWeights) : new RuleBasedPriorityScorer();
        String method = useMl ? "ml" : "rule";

        List<PriorityResult> results = scorer.scoreBatch(enriched);

        Map<String, PriorityResult> resultMap = new HashMap<>();
        for (PriorityResult pr : results) {
            resultMap.put(String.valueOf(pr.getWorkItemId()), pr);
        }

        List<PrioritizeResponse.ItemPriorityResult> output = new ArrayList<>();
        for (WorkItem item : enriched) {
            PrioritizeResponse.ItemPriorityResult itemResult = new PrioritizeResponse.ItemPriorityResult();
            itemResult.setWorkItem(item);
            PriorityResult pr = resultMap.get(String.valueOf(item.getId()));
            itemResult.setResult(pr);
            itemResult.setNeedsFieldReview(needsReview(item));
            output.add(itemResult);
        }

        String batchId = UUID.randomUUID().toString();
        prioritizationService.recordBatch(batchId, tenantId, enriched, results);

        PrioritizeResponse response = new PrioritizeResponse();
        response.setBatchId(batchId);
        response.setTenantId(tenantId);
        response.setScoringMethod(method);
        response.setItems(output);
        return ResponseEntity.ok(response);
    }

    private boolean needsReview(WorkItem item) {
        return isNotProvided(item.getDeadline())
                || isNotProvided(item.getBusinessValue())
                || isNotProvided(item.getStakeholderPriority())
                || isNotProvided(item.getEffortEstimate());
    }

    private boolean isNotProvided(com.waypoint.domain.FieldValue<?> fv) {
        return fv == null || fv.getStatus() != com.waypoint.domain.FieldStatus.PROVIDED;
    }

    private boolean hasValidRanges(List<WorkItem> items) {
        for (WorkItem item : items) {
            if (item.getId() == null) return false;
            if (item.getBlockingCount() < 0) return false;
            if (isExtremeOutOfRange(item.getBusinessValue(), 0, 12)) return false;
            if (isExtremeOutOfRange(item.getStakeholderPriority(), 0, 12)) return false;
            if (item.getEffortEstimate() != null && item.getEffortEstimate().getValue() != null) {
                double eff = item.getEffortEstimate().getValue();
                if (!Double.isFinite(eff) || eff < 0.0) return false;
            }
        }
        return true;
    }

    private boolean isExtremeOutOfRange(com.waypoint.domain.FieldValue<Integer> fv, int minAllowed, int maxAllowed) {
        if (fv == null || fv.getValue() == null) return false;
        int v = fv.getValue();
        return v < minAllowed || v > maxAllowed;
    }

    @PostMapping("/review")
    public ResponseEntity<ReviewResponse> review(@RequestBody ReviewRequest request, HttpServletRequest httpRequest) {
        Long tenantId = request.getTenantId();
        Object authTenant = httpRequest.getAttribute("tenantId");
        if (authTenant != null && !authTenant.toString().equals(String.valueOf(tenantId))) {
            return ResponseEntity.status(403).build();
        }
        ReviewResponse response = new ReviewResponse();
        response.setTenantId(tenantId);
        response.setBatchId(request.getBatchId());
        response.setUpdatedItems(new ArrayList<>());
        if (request.getDecisions() == null) {
            return ResponseEntity.ok(response);
        }

        for (ReviewRequest.Decision decision : request.getDecisions()) {
            response.getUpdatedItems().add(String.valueOf(decision.getWorkItemId()));
        }

        prioritizationService.processReview(tenantId, request.getBatchId(), request.getDecisions());

        return ResponseEntity.ok(response);
    }
}
