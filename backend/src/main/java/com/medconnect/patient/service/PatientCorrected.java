package com.medconnect.patient.service;

import java.util.UUID;

/** Something that is printed on prescriptions has changed. */
public record PatientCorrected(UUID patientId, UUID clinicId) {}
