package com.waypoint.feedback;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "learned_weights")
public class LearnedWeights {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, unique = true)
    private Long tenantId;

    @Column(name = "feedback_count", nullable = false)
    private Long feedbackCount = 0L;

    @Column(name = "deadline_weight", nullable = false)
    private double deadlineWeight = 0.35;

    @Column(name = "business_value_weight", nullable = false)
    private double businessValueWeight = 0.30;

    @Column(name = "stakeholder_priority_weight", nullable = false)
    private double stakeholderPriorityWeight = 0.15;

    @Column(name = "dependency_pressure_weight", nullable = false)
    private double dependencyPressureWeight = 0.15;

    @Column(name = "effort_favorability_weight", nullable = false)
    private double effortFavorabilityWeight = 0.05;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getFeedbackCount() { return feedbackCount; }
    public void setFeedbackCount(Long feedbackCount) { this.feedbackCount = feedbackCount; }
    public double getDeadlineWeight() { return deadlineWeight; }
    public void setDeadlineWeight(double deadlineWeight) { this.deadlineWeight = deadlineWeight; }
    public double getBusinessValueWeight() { return businessValueWeight; }
    public void setBusinessValueWeight(double businessValueWeight) { this.businessValueWeight = businessValueWeight; }
    public double getStakeholderPriorityWeight() { return stakeholderPriorityWeight; }
    public void setStakeholderPriorityWeight(double stakeholderPriorityWeight) { this.stakeholderPriorityWeight = stakeholderPriorityWeight; }
    public double getDependencyPressureWeight() { return dependencyPressureWeight; }
    public void setDependencyPressureWeight(double dependencyPressureWeight) { this.dependencyPressureWeight = dependencyPressureWeight; }
    public double getEffortFavorabilityWeight() { return effortFavorabilityWeight; }
    public void setEffortFavorabilityWeight(double effortFavorabilityWeight) { this.effortFavorabilityWeight = effortFavorabilityWeight; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public double[] asArray() {
        return new double[] { deadlineWeight, businessValueWeight, stakeholderPriorityWeight, dependencyPressureWeight, effortFavorabilityWeight };
    }

    public void fromArray(double[] values) {
        deadlineWeight = values[0];
        businessValueWeight = values[1];
        stakeholderPriorityWeight = values[2];
        dependencyPressureWeight = values[3];
        effortFavorabilityWeight = values[4];
    }

    public double sum() {
        return deadlineWeight + businessValueWeight + stakeholderPriorityWeight + dependencyPressureWeight + effortFavorabilityWeight;
    }
}
