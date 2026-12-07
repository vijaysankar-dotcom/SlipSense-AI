package com.slipsense.model;

import java.time.LocalDateTime;

/**
 * Represents the outcome of a floor image classification and its alert status.
 */
public class DetectionResult {

    public enum Classification {
        WET_FLOOR,
        DRY_FLOOR,
        UNCERTAIN,
        MODEL_NOT_CONFIGURED
    }

    private final String imageName;
    private final Classification classification;
    private final Double confidence;
    private final LocalDateTime timestamp;
    private final String alertStatus;

    public DetectionResult(
            String imageName,
            Classification classification,
            Double confidence,
            LocalDateTime timestamp,
            String alertStatus) {
        this.imageName = imageName;
        this.classification = classification;
        this.confidence = confidence;
        this.timestamp = timestamp;
        this.alertStatus = alertStatus;
    }

    public String getImageName() {
        return imageName;
    }

    public Classification getClassification() {
        return classification;
    }

    public Double getConfidence() {
        return confidence;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getAlertStatus() {
        return alertStatus;
    }
}
