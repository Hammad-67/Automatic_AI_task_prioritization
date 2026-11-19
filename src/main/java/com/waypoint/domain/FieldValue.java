package com.waypoint.domain;

public class FieldValue<T> {
    private T value;
    private FieldStatus status;
    private Double confidence;
    private String rationale;

    public FieldValue() {
    }

    public FieldValue(T value, FieldStatus status, Double confidence, String rationale) {
        this.value = value;
        this.status = status;
        this.confidence = confidence;
        this.rationale = rationale;
    }

    public static <T> FieldValue<T> of(T value, FieldStatus status, Double confidence, String rationale) {
        return new FieldValue<>(value, status, confidence, rationale);
    }

    public static <T> FieldValue<T> missing() {
        return new FieldValue<>(null, FieldStatus.MISSING, null, null);
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    public FieldStatus getStatus() {
        return status;
    }

    public void setStatus(FieldStatus status) {
        this.status = status;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public String getRationale() {
        return rationale;
    }

    public void setRationale(String rationale) {
        this.rationale = rationale;
    }
}
