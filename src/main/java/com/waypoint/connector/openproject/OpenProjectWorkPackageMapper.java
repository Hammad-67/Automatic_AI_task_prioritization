package com.waypoint.connector.openproject;

import com.waypoint.domain.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

public class OpenProjectWorkPackageMapper {
    public static final String BUSINESS_VALUE_FIELD = "customField1";
    public static final String STAKEHOLDER_PRIORITY_FIELD = "customField2";

    @SuppressWarnings("unchecked")
    public static WorkItem toWorkItem(Map<String, Object> wp, OpenProjectProperties props, Long tenantId) {
        Object id = wp.get("id");
        String subject = wp.get("subject") != null ? String.valueOf(wp.get("subject")) : "";
        String description = extractDescription(wp.get("description"));

        Map<String, Object> links = wp.get("_links") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String typeTitle = extractLinkedTitle(links.get("type"));
        String statusTitle = extractLinkedTitle(links.get("status"));

        WorkItemType type = mapType(typeTitle);
        WorkItemStatus status = mapStatus(statusTitle);

        FieldValue<LocalDate> deadline = parseDeadline(wp.get("dueDate") != null ? wp.get("dueDate") : wp.get("date"));
        String bvField = props != null && props.getCustomField1() != null ? props.getCustomField1() : BUSINESS_VALUE_FIELD;
        String spField = props != null && props.getCustomField2() != null ? props.getCustomField2() : STAKEHOLDER_PRIORITY_FIELD;

        FieldValue<Integer> businessValue = parseIntField(wp.get(bvField));
        FieldValue<Integer> stakeholderPriority = parseIntField(wp.get(spField));
        FieldValue<Double> effort = parseEffort(wp.get("storyPoints"), wp.get("estimatedTime"));

        double progress = wp.get("percentageDone") instanceof Number n ? n.doubleValue() : 0.0;
        int blockingCount = wp.get("blockingCount") instanceof Number n ? Math.max(0, n.intValue()) : 0;

        Map<String, Object> customFields = new HashMap<>();
        if (wp.get("lockVersion") != null) {
            customFields.put("lockVersion", wp.get("lockVersion"));
        }
        if (typeTitle != null) {
            customFields.put("openProjectType", typeTitle);
        }

        return WorkItem.builder()
                .id(id)
                .externalId(id == null ? null : String.valueOf(id))
                .sourceSystem("openproject")
                .tenantId(tenantId)
                .type(type)
                .title(subject)
                .description(description)
                .status(status)
                .blockingCount(blockingCount)
                .deadline(deadline)
                .businessValue(businessValue)
                .stakeholderPriority(stakeholderPriority)
                .effortEstimate(effort)
                .progressPercent(progress)
                .customFields(customFields)
                .build();
    }

    private static String extractDescription(Object descObj) {
        if (descObj instanceof Map<?, ?> map) {
            Object raw = map.get("raw");
            if (raw != null && !String.valueOf(raw).isBlank()) {
                return String.valueOf(raw);
            }
            Object html = map.get("html");
            return html == null ? "" : String.valueOf(html).replaceAll("<[^>]+>", " ").trim();
        }
        return descObj == null ? "" : String.valueOf(descObj);
    }

    private static String extractLinkedTitle(Object linkObj) {
        if (linkObj instanceof Map<?, ?> map && map.get("title") != null) {
            return String.valueOf(map.get("title"));
        }
        return null;
    }

    private static WorkItemType mapType(String typeTitle) {
        if (typeTitle == null) return WorkItemType.TASK;
        String lower = typeTitle.toLowerCase(Locale.ROOT);
        if (lower.contains("project") || lower.contains("phase") || lower.contains("milestone") || lower.contains("epic")) {
            return WorkItemType.PROJECT;
        }
        return WorkItemType.TASK;
    }

    private static WorkItemStatus mapStatus(String statusTitle) {
        if (statusTitle == null) return WorkItemStatus.TODO;
        String lower = statusTitle.toLowerCase(Locale.ROOT);
        if (lower.contains("closed") || lower.contains("done") || lower.contains("resolved")) {
            return WorkItemStatus.DONE;
        }
        if (lower.contains("progress") || lower.contains("developing")) {
            return WorkItemStatus.IN_PROGRESS;
        }
        if (lower.contains("hold") || lower.contains("block") || lower.contains("reject")) {
            return WorkItemStatus.BLOCKED;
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
            int clamped = Math.max(1, Math.min(10, n.intValue()));
            return FieldValue.of(clamped, FieldStatus.PROVIDED, 1.0, null);
        }
        if (val instanceof String s && !s.isBlank()) {
            try {
                int clamped = Math.max(1, Math.min(10, Integer.parseInt(s.trim())));
                return FieldValue.of(clamped, FieldStatus.PROVIDED, 1.0, null);
            } catch (NumberFormatException ignored) {
            }
        }
        return FieldValue.missing();
    }

    private static FieldValue<Double> parseEffort(Object storyPoints, Object estimatedTime) {
        if (storyPoints instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() > 0) {
            return FieldValue.of(n.doubleValue(), FieldStatus.PROVIDED, 1.0, null);
        }
        if (estimatedTime instanceof String iso && !iso.isBlank()) {
            try {
                Duration d = Duration.parse(iso.trim());
                double hours = d.toMinutes() / 60.0;
                if (hours > 0) {
                    return FieldValue.of(hours, FieldStatus.PROVIDED, 1.0, null);
                }
            } catch (Exception ignored) {
            }
        }
        return FieldValue.missing();
    }
}
