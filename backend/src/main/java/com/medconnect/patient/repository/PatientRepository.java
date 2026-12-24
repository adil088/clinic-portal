package com.medconnect.patient.repository;

import com.medconnect.patient.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    /** Held until commit, so two parallel registrations of one person cannot create duplicates. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:phone, 0))) l", nativeQuery = true)
    int lockPhone(String phone);
}
