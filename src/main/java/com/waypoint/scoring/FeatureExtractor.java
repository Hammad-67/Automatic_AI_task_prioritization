package com.waypoint.scoring;

import com.waypoint.domain.FieldStatus;
import com.waypoint.domain.FieldValue;
import com.waypoint.domain.WorkItem;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

public class FeatureExtractor {

    public static double deadlineUrgency(WorkItem item, List<WorkItem> batch) {
        if (item == null) return 0.2;
        FieldValue<LocalDate> deadline = item.getDeadline();
        if (deadline == null || deadline.getValue() == null) {
            return 0.2;
        }
        LocalDate dueDate = deadline.getValue();
        LocalDate today = LocalDate.now();
        long daysRemaining = java.time.temporal.ChronoUnit.DAYS.between(today, dueDate);
        if (daysRemaining <= 0) return 1.0;
        if (daysRemaining >= 90) return 0.05;
        return 1.0 - (daysRemaining / 90.0);
    }

    public static double normalizeBusinessValue(int value) {
        int clamped = Math.max(1, Math.min(10, value));
        return (clamped - 1) / 9.0;
    }

    public static double dependencyPressure(WorkItem item, List<WorkItem> batch) {
        if (batch == null || batch.isEmpty()) return 0.0;
        int max = batch.stream()
                .filter(java.util.Objects::nonNull)
                .mapToInt(w -> Math.max(0, w.getBlockingCount()))
                .max()
                .orElse(0);
        if (max <= 0) return 0.0;
        int count = Math.max(0, item.getBlockingCount());
        return Math.min(1.0, count / (double) max);
    }

    public static double effortFavorability(WorkItem item, List<WorkItem> batch) {
        FieldValue<Double> effortEstimate = item.getEffortEstimate();
        if (effortEstimate == null || effortEstimate.getValue() == null || !Double.isFinite(effortEstimate.getValue())) return 0.5;
        double itemEffort = Math.max(0.0, effortEstimate.getValue());
        double max = batch == null || batch.isEmpty() ? itemEffort : batch.stream()
                .filter(java.util.Objects::nonNull)
                .map(WorkItem::getEffortEstimate)
                .filter(v -> v != null && v.getValue() != null && Double.isFinite(v.getValue()))
                .mapToDouble(v -> Math.max(0.0, v.getValue()))
                .max()
                .orElse(itemEffort);
        if (max <= 0) return 0.5;
        return Math.max(0.0, Math.min(1.0, 1.0 - (itemEffort / max)));
    }

    public static ScoringFeatures extractFeatures(WorkItem item, List<WorkItem> batch) {
        if (batch == null) batch = List.of(item);
        return new ScoringFeatures(
                deadlineUrgency(item, batch),
                item.getBusinessValue() != null && item.getBusinessValue().getValue() != null
                        ? normalizeBusinessValue(item.getBusinessValue().getValue())
                        : 0.5,
                item.getStakeholderPriority() != null && item.getStakeholderPriority().getValue() != null
                        ? normalizeBusinessValue(item.getStakeholderPriority().getValue())
                        : 0.5,
                dependencyPressure(item, batch),
                effortFavorability(item, batch)
        );
    }
}
