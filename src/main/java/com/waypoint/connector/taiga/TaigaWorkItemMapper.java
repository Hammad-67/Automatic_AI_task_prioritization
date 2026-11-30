package com.waypoint.connector.taiga;

import com.waypoint.domain.*;

import java.time.LocalDate;
import java.util.*;

public class TaigaWorkItemMapper {
    public static final String BUSINESS_VALUE_FIELD = "business_value";
    public static final String STAKEHOLDER_PRIORITY_FIELD = "stakeholder_priority";

    @SuppressWarnings("unchecked")
    public static WorkItem toWorkItem(Map<String, Object> story, Long tenantId) {
        Object id = story.get("id");
        String subject = story.get("subject") != null ? String.valueOf(story.get("subject")) : "";
        String description = story.get("description") != null ? String.valueOf(story.get("description")) : "";

        WorkItemStatus status = mapStatus(story);
        WorkItemType type = Boolean.TRUE.equals(story.get("is_epic")) ? WorkItemType.PROJECT : WorkItemType.TASK;

        FieldValue<LocalDate> deadline = parseDeadline(story.get("due_date"));
        FieldValue<Double> effort = story.get("total_points") instanceof Number n && n.doubleValue() > 0
                ? FieldValue.of(n.doubleValue(), FieldStatus.PROVIDED, 1.0, null)
                : FieldValue.missing();

        Map<String, Object> attrs = story.get("attributes_values") instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of();

        Object bvRaw = story.containsKey(BUSINESS_VALUE_FIELD) ? story.get(BUSINESS_VALUE_FIELD) : attrs.get(BUSINESS_VALUE_FIELD);
        Object spRaw = story.containsKey(STAKEHOLDER_PRIORITY_FIELD) ? story.get(STAKEHOLDER_PRIORITY_FIELD) : attrs.get(STAKEHOLDER_PRIORITY_FIELD);

        int blockingCount = story.get("blocking_count") instanceof Number n ? Math.max(0, n.intValue()) : 0;

        Map<String, Object> customFields = new HashMap<>();
        if (story.get("version") != null) {
            customFields.put("version", story.get("version"));
        }
        if (story.get("ref") != null) {
            customFields.put("ref", story.get("ref"));
        }

        return WorkItem.builder()
                .id(id)
                .externalId(id == null ? null : String.valueOf(id))
                .sourceSystem("taiga")
                .tenantId(tenantId)
                .type(type)
                .title(subject)
                .description(description)
                .status(status)
                .blockingCount(blockingCount)
                .deadline(deadline)
                .businessValue(parseIntField(bvRaw))
                .stakeholderPriority(parseIntField(spRaw))
                .effortEstimate(effort)
                .customFields(customFields)
                .build();
    }

    private static WorkItemStatus mapStatus(Map<String, Object> story) {
        if (Boolean.TRUE.equals(story.get("is_blocked"))) {
            return WorkItemStatus.BLOCKED;
        }
        if (Boolean.TRUE.equals(story.get("is_closed"))) {
            return WorkItemStatus.DONE;
        }
        if (story.get("status_extra_info") instanceof Map<?, ?> info && info.get("name") != null) {
            String lower = String.valueOf(info.get("name")).toLowerCase(Locale.ROOT);
            if (lower.contains("done") || lower.contains("closed")) {
                return WorkItemStatus.DONE;
            }
            if (lower.contains("progress") || lower.contains("review") || lower.contains("test")) {
                return WorkItemStatus.IN_PROGRESS;
            }
        }
        return WorkItemStatus.TODO;
    }

    private static FieldValue<LocalDate> parseDeadline(Object val) {
        if (val == null || String.valueOf(val).isBlank()) {
            return FieldValue.missing();
        }
        try {
            return FieldValue.of(LocalDate.parse(String.valueOf(val).substring(0, 10)), FieldStatus.PROVIDED, 1.0, null);
        } catch (Exception e) {
            return FieldValue.missing();
        }
    }

    private static FieldValue<Integer> parseIntField(Object val) {
        if (val instanceof Number n) {
            return FieldValue.of(Math.max(1, Math.min(10, n.intValue())), FieldStatus.PROVIDED, 1.0, null);
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                return FieldValue.of(Math.max(1, Math.min(10, Integer.parseInt(s.trim()))), FieldStatus.PROVIDED, 1.0, null);
            } catch (NumberFormatException ignored) {
            }
        }
        return FieldValue.missing();
    }
}
