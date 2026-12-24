package com.medconnect.prescription.entity;

public enum MedicineTiming {
    AFTER_FOOD("After food"), BEFORE_FOOD("Before food"), WITH_FOOD("With food"), BEDTIME("At bedtime");

    public final String label;

    MedicineTiming(String label) {
        this.label = label;
    }
}
