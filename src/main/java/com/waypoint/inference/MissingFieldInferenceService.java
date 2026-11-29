package com.waypoint.inference;

import com.waypoint.domain.FieldStatus;
import com.waypoint.domain.FieldValue;
import com.waypoint.domain.WorkItem;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MissingFieldInferenceService {

    public WorkItem inferMissingFields(WorkItem item, List<WorkItem> batch) {
        WorkItem copy = clone(item);
        if (copy.getDeadline() == null || copy.getDeadline().getStatus() == FieldStatus.MISSING) {
            inferDeadline(copy, batch);
        }
        if (copy.getBusinessValue() == null || copy.getBusinessValue().getStatus() == FieldStatus.MISSING) {
            inferBusinessValue(copy);
        }
        if (copy.getStakeholderPriority() == null || copy.getStakeholderPriority().getStatus() == FieldStatus.MISSING) {
            inferStakeholderPriority(copy);
        }
        if (copy.getEffortEstimate() == null || copy.getEffortEstimate().getStatus() == FieldStatus.MISSING) {
            inferEffort(copy);
        }
        return copy;
    }

    private void inferDeadline(WorkItem item, List<WorkItem> batch) {
        if (batch == null) { batch = List.of(item); }
        LocalDate earliestDeadline = null;
        for (WorkItem candidate : batch) {
            if (candidate == null || candidate == item) continue;
            boolean isBlocker = candidate.getBlockedByIds() != null &&
                    candidate.getBlockedByIds().stream().anyMatch(b -> String.valueOf(b).equals(String.valueOf(item.getId())));
            boolean isBlockedBy = item.getBlockedByIds() != null &&
                    item.getBlockedByIds().stream().anyMatch(b -> String.valueOf(b).equals(String.valueOf(candidate.getId())));

            if ((isBlocker || isBlockedBy) && candidate.getDeadline() != null && candidate.getDeadline().getValue() != null) {
                LocalDate d = candidate.getDeadline().getValue();
                if (earliestDeadline == null || d.isBefore(earliestDeadline)) {
                    earliestDeadline = d;
                }
            }
        }
        if (earliestDeadline != null) {
            item.setDeadline(FieldValue.of(earliestDeadline, FieldStatus.INFERRED, 0.75, "Inherited earliest blocked task deadline."));
            return;
        }
        if (item.getCustomFields() != null && item.getCustomFields().containsKey("parentDeadline")) {
            Object value = item.getCustomFields().get("parentDeadline");
            if (value != null && !String.valueOf(value).isBlank()) {
                LocalDate due = LocalDate.parse(String.valueOf(value));
                item.setDeadline(FieldValue.of(due, FieldStatus.INFERRED, 0.6, "Used parent deadline custom field."));
                return;
            }
        }
        item.setDeadline(FieldValue.missing());
    }

    private void inferBusinessValue(WorkItem item) {
        String text = (item.getDescription() == null) ? "" : item.getDescription().toLowerCase(Locale.ROOT);
        if (containsAny(text, "critical", "compliance", "security", "outage", "revenue", "contract", "sla", "regulatory")) {
            item.setBusinessValue(FieldValue.of(8, FieldStatus.INFERRED, 0.55, "High-impact keywords detected in description."));
            return;
        }
        if (containsAny(text, "nice to have", "minor", "cosmetic", "cleanup", "someday")) {
            item.setBusinessValue(FieldValue.of(3, FieldStatus.INFERRED, 0.5, "Low-impact keywords detected in description."));
            return;
        }
        if (item.getStakeholderPriority() != null && item.getStakeholderPriority().getValue() != null) {
            item.setBusinessValue(FieldValue.of(item.getStakeholderPriority().getValue(), FieldStatus.INFERRED, 0.4, "Proxying business value from stakeholder priority."));
            return;
        }
        item.setBusinessValue(FieldValue.of(5, FieldStatus.INFERRED, 0.2, "Neutral default business value applied."));
    }

    private void inferStakeholderPriority(WorkItem item) {
        String role = item.getCustomFields() != null && item.getCustomFields().containsKey("stakeholderRole") ? String.valueOf(item.getCustomFields().get("stakeholderRole")).toLowerCase(Locale.ROOT) : "";
        if (role.contains("executive") || role.contains("c-level")) {
            item.setStakeholderPriority(FieldValue.of(9, FieldStatus.INFERRED, 0.6, "Stakeholder role indicates executive sponsorship."));
            return;
        }
        if (role.contains("customer") || role.contains("client")) {
            item.setStakeholderPriority(FieldValue.of(7, FieldStatus.INFERRED, 0.55, "Stakeholder role indicates customer-facing priority."));
            return;
        }
        if (role.contains("internal")) {
            item.setStakeholderPriority(FieldValue.of(5, FieldStatus.INFERRED, 0.5, "Stakeholder role indicates internal priority."));
            return;
        }
        if (item.getBusinessValue() != null && item.getBusinessValue().getValue() != null) {
            item.setStakeholderPriority(FieldValue.of(item.getBusinessValue().getValue(), FieldStatus.INFERRED, 0.35, "Proxying stakeholder priority from business value."));
            return;
        }
        item.setStakeholderPriority(FieldValue.of(5, FieldStatus.INFERRED, 0.2, "Neutral default stakeholder priority applied."));
    }

    private void inferEffort(WorkItem item) {
        String description = item.getDescription() == null ? "" : item.getDescription();
        int wordCount = description.trim().isEmpty() ? 0 : description.trim().split("\\s+").length;
        double estimated = Math.max(1.0, Math.min(13.0, wordCount / 15.0));
        item.setEffortEstimate(FieldValue.of(estimated, FieldStatus.INFERRED, 0.3, "Placeholder estimate based on description length (not calibrated to story points; review recommended)."));
    }

    private boolean containsAny(String text, String... needles) {
        return Arrays.stream(needles).anyMatch(text::contains);
    }

    private WorkItem clone(WorkItem original) {
        WorkItem copy = new WorkItem();
        copy.setId(original.getId());
        copy.setExternalId(original.getExternalId());
        copy.setSourceSystem(original.getSourceSystem());
        copy.setTenantId(original.getTenantId());
        copy.setType(original.getType());
        copy.setTitle(original.getTitle());
        copy.setDescription(original.getDescription());
        copy.setStatus(original.getStatus());
        copy.setBlockedByIds(original.getBlockedByIds() == null ? List.of() : original.getBlockedByIds());
        copy.setBlockingCount(original.getBlockingCount());
        copy.setDeadline(original.getDeadline());
        copy.setBusinessValue(original.getBusinessValue());
        copy.setStakeholderPriority(original.getStakeholderPriority());
        copy.setEffortEstimate(original.getEffortEstimate());
        copy.setProgressPercent(original.getProgressPercent());
        copy.setCustomFields(original.getCustomFields() == null ? Map.of() : original.getCustomFields());
        copy.setCreatedAt(original.getCreatedAt());
        copy.setUpdatedAt(original.getUpdatedAt());
        return copy;
    }
}
