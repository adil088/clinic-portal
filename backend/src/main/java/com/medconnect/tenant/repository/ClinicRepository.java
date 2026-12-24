package com.medconnect.tenant.repository;

import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.entity.ClinicStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {
    boolean existsByIdAndStatus(UUID id, ClinicStatus status);

    /** Row lock makes the numbers unique and gap-free per clinic. */
    @Query(value = "UPDATE clinic SET last_mrn = last_mrn + 1 WHERE id = :clinicId RETURNING last_mrn", nativeQuery = true)
    int incrementMrn(UUID clinicId);
}
