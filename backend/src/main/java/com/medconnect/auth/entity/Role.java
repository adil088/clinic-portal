package com.medconnect.auth.entity;

public enum Role {
    SUPER_ADMIN("super admin"), CLINIC_ADMIN("clinic admin"), DOCTOR("doctor"), RECEPTIONIST("receptionist");

    /** As shown to people. */
    public final String label;

    Role(String label) {
        this.label = label;
    }

    public boolean needsTwoSteps() {
        return this == SUPER_ADMIN || this == CLINIC_ADMIN;
    }
}
