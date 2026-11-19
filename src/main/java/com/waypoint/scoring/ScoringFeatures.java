package com.waypoint.scoring;

public class ScoringFeatures {
    private double deadlineUrgency;
    private double businessValue;
    private double stakeholderPriority;
    private double dependencyPressure;
    private double effortFavorability;

    public ScoringFeatures() {}

    public ScoringFeatures(double deadlineUrgency, double businessValue, double stakeholderPriority, double dependencyPressure, double effortFavorability) {
        this.deadlineUrgency = deadlineUrgency;
        this.businessValue = businessValue;
        this.stakeholderPriority = stakeholderPriority;
        this.dependencyPressure = dependencyPressure;
        this.effortFavorability = effortFavorability;
    }

    public double getDeadlineUrgency() { return deadlineUrgency; }
    public void setDeadlineUrgency(double deadlineUrgency) { this.deadlineUrgency = deadlineUrgency; }
    public double getBusinessValue() { return businessValue; }
    public void setBusinessValue(double businessValue) { this.businessValue = businessValue; }
    public double getStakeholderPriority() { return stakeholderPriority; }
    public void setStakeholderPriority(double stakeholderPriority) { this.stakeholderPriority = stakeholderPriority; }
    public double getDependencyPressure() { return dependencyPressure; }
    public void setDependencyPressure(double dependencyPressure) { this.dependencyPressure = dependencyPressure; }
    public double getEffortFavorability() { return effortFavorability; }
    public void setEffortFavorability(double effortFavorability) { this.effortFavorability = effortFavorability; }
}
