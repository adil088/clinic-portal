package com.medconnect.auth.entity;

public enum Role {
    SUPER_ADMIN, CLINIC_ADMIN, DOCTOR, RECEPTIONIST;

    public boolean needsTwoSteps() {
        return this == SUPER_ADMIN || this == CLINIC_ADMIN;
    }
}
