package com.waypoint.feedback;

public class LearnedWeights {
    private Long tenantId;
    private Long feedbackCount = 0L;
    private double deadlineWeight = 0.35;
    private double businessValueWeight = 0.30;
    private double stakeholderPriorityWeight = 0.15;
    private double dependencyPressureWeight = 0.15;
    private double effortFavorabilityWeight = 0.05;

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

    public double[] asArray() {
        return new double[] { deadlineWeight, businessValueWeight, stakeholderPriorityWeight, dependencyPressureWeight, effortFavorabilityWeight};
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
