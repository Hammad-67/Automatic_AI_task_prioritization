package com.waypoint;

import com.waypoint.domain.*;
import com.waypoint.inference.MissingFieldInferenceService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InferenceTests {

    @Test
    void deadlineInheritsEarliestDeadlineFromBlockedTasks() {
        WorkItem parent = WorkItem.builder().id(1L).deadline(FieldValue.of(LocalDate.now().plusDays(4), FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem child = WorkItem.builder().id(2L).blockedByIds(List.of(1L)).deadline(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(child, List.of(parent, child));
        assertEquals(FieldStatus.INFERRED, inferred.getDeadline().getStatus());
        assertEquals(0.75, inferred.getDeadline().getConfidence(), 0.0001);
        assertEquals(parent.getDeadline().getValue(), inferred.getDeadline().getValue());
    }

    @Test
    void deadlineInheritsEarliestDeadlineWhenBlockingOtherTask() {
        // Blocker task without deadline inherits from child that it blocks
        WorkItem blocker = WorkItem.builder().id("iBlocker").deadline(FieldValue.missing()).build();
        WorkItem blocked = WorkItem.builder().id("iBlocked").blockedByIds(List.of("iBlocker"))
                .deadline(FieldValue.of(LocalDate.now().plusDays(3), FieldStatus.PROVIDED, 1.0, null)).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(blocker, List.of(blocker, blocked));
        assertEquals(FieldStatus.INFERRED, inferred.getDeadline().getStatus());
        assertEquals(0.75, inferred.getDeadline().getConfidence(), 0.0001);
        assertEquals(blocked.getDeadline().getValue(), inferred.getDeadline().getValue());
    }

    @Test
    void deadlineFallsBackToParentCustomField() {
        LocalDate parentDue = LocalDate.now().plusDays(12);
        WorkItem item = WorkItem.builder().id(3L).deadline(FieldValue.missing())
                .customFields(Map.of("parentDeadline", parentDue.toString())).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(FieldStatus.INFERRED, inferred.getDeadline().getStatus());
        assertEquals(0.60, inferred.getDeadline().getConfidence(), 0.0001);
        assertEquals(parentDue, inferred.getDeadline().getValue());
    }

    @Test
    void deadlineWithNoSignalRemainsMissing() {
        WorkItem item = WorkItem.builder().id(99L).title("Isolated task").deadline(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(FieldStatus.MISSING, inferred.getDeadline().getStatus());
        assertNull(inferred.getDeadline().getValue());
        assertNull(inferred.getDeadline().getConfidence());
    }

    @Test
    void businessValueBoostsForHighImpactKeywords() {
        WorkItem item = WorkItem.builder().id(4L).description("Critical security compliance outage affecting revenue SLA")
                .businessValue(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(8, inferred.getBusinessValue().getValue());
        assertEquals(0.55, inferred.getBusinessValue().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getBusinessValue().getStatus());
    }

    @Test
    void businessValueReducesForLowImpactText() {
        WorkItem item = WorkItem.builder().id(5L).description("Minor cosmetic cleanup someday")
                .businessValue(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(3, inferred.getBusinessValue().getValue());
        assertEquals(0.50, inferred.getBusinessValue().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getBusinessValue().getStatus());
    }

    @Test
    void businessValueProxiesFromStakeholderPriority() {
        WorkItem item = WorkItem.builder().id(6L).description("A plain task")
                .businessValue(FieldValue.missing())
                .stakeholderPriority(FieldValue.of(7, FieldStatus.PROVIDED, 1.0, null)).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(7, inferred.getBusinessValue().getValue());
        assertEquals(0.40, inferred.getBusinessValue().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getBusinessValue().getStatus());
    }

    @Test
    void businessValueDefaultFallback() {
        WorkItem item = WorkItem.builder().id(60L).description("Ordinary refactoring")
                .businessValue(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(5, inferred.getBusinessValue().getValue());
        assertEquals(0.20, inferred.getBusinessValue().getConfidence(), 0.0001);
    }

    @Test
    void stakeholderPriorityUsesExecutiveRole() {
        WorkItem item = WorkItem.builder().id(7L).stakeholderPriority(FieldValue.missing())
                .customFields(Map.of("stakeholderRole", "executive sponsor")).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(9, inferred.getStakeholderPriority().getValue());
        assertEquals(0.60, inferred.getStakeholderPriority().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getStakeholderPriority().getStatus());
    }

    @Test
    void stakeholderPriorityUsesCustomerRole() {
        WorkItem item = WorkItem.builder().id(8L).stakeholderPriority(FieldValue.missing())
                .customFields(Map.of("stakeholderRole", "client facing lead")).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(7, inferred.getStakeholderPriority().getValue());
        assertEquals(0.55, inferred.getStakeholderPriority().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getStakeholderPriority().getStatus());
    }

    @Test
    void stakeholderPriorityUsesInternalRole() {
        WorkItem item = WorkItem.builder().id(80L).stakeholderPriority(FieldValue.missing())
                .customFields(Map.of("stakeholderRole", "internal team")).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(5, inferred.getStakeholderPriority().getValue());
        assertEquals(0.50, inferred.getStakeholderPriority().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getStakeholderPriority().getStatus());
    }

    @Test
    void stakeholderPriorityProxiesFromBusinessValue() {
        WorkItem item = WorkItem.builder().id(81L).stakeholderPriority(FieldValue.missing())
                .businessValue(FieldValue.of(6, FieldStatus.PROVIDED, 1.0, null)).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(6, inferred.getStakeholderPriority().getValue());
        assertEquals(0.35, inferred.getStakeholderPriority().getConfidence(), 0.0001);
    }

    @Test
    void effortEstimateUsesDescriptionWordCount() {
        // 15 words -> 15 / 15.0 = 1.0
        WorkItem item = WorkItem.builder().id(9L)
                .description("One two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen")
                .effortEstimate(FieldValue.missing()).build();
        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem inferred = service.inferMissingFields(item, List.of(item));
        assertEquals(1.0, inferred.getEffortEstimate().getValue(), 0.0001);
        assertEquals(0.30, inferred.getEffortEstimate().getConfidence(), 0.0001);
        assertEquals(FieldStatus.INFERRED, inferred.getEffortEstimate().getStatus());

        // 45 words -> 45 / 15.0 = 3.0
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 45; i++) sb.append("task").append(i).append(" ");
        WorkItem item45 = WorkItem.builder().id(90L).description(sb.toString()).effortEstimate(FieldValue.missing()).build();
        WorkItem inferred45 = service.inferMissingFields(item45, List.of(item45));
        assertEquals(3.0, inferred45.getEffortEstimate().getValue(), 0.0001);
        assertEquals(0.30, inferred45.getEffortEstimate().getConfidence(), 0.0001);
    }

    @Test
    void providedFieldsAreNeverOverwritten() {
        LocalDate providedDeadline = LocalDate.now().plusDays(20);
        WorkItem item = WorkItem.builder().id(100L)
                .deadline(FieldValue.of(providedDeadline, FieldStatus.PROVIDED, 1.0, null))
                .businessValue(FieldValue.of(2, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(4, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(8.0, FieldStatus.PROVIDED, 1.0, null))
                .description("Critical security compliance outage affecting revenue SLA") // would infer bv=8 if missing
                .customFields(Map.of("stakeholderRole", "executive sponsor")) // would infer sp=9 if missing
                .build();

        MissingFieldInferenceService service = new MissingFieldInferenceService();
        WorkItem enriched = service.inferMissingFields(item, List.of(item));

        assertEquals(FieldStatus.PROVIDED, enriched.getDeadline().getStatus());
        assertEquals(providedDeadline, enriched.getDeadline().getValue());
        assertEquals(FieldStatus.PROVIDED, enriched.getBusinessValue().getStatus());
        assertEquals(2, enriched.getBusinessValue().getValue());
        assertEquals(FieldStatus.PROVIDED, enriched.getStakeholderPriority().getStatus());
        assertEquals(4, enriched.getStakeholderPriority().getValue());
        assertEquals(FieldStatus.PROVIDED, enriched.getEffortEstimate().getStatus());
        assertEquals(8.0, enriched.getEffortEstimate().getValue(), 0.0001);
    }
}
