package com.medconnect.prescription.repository;

import com.medconnect.prescription.entity.Prescription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface PrescriptionRepository extends JpaRepository<Prescription, UUID> {
    Optional<Prescription> findByIdAndClinicId(UUID id, UUID clinicId);

    @Query("""
            select p from Prescription p where p.visit.id = :visitId and p.clinicId = :clinicId
              and p.status in (com.medconnect.prescription.entity.PrescriptionStatus.ACTIVE,
                               com.medconnect.prescription.entity.PrescriptionStatus.COMPLETED)
            """)
    Optional<Prescription> findCurrent(UUID visitId, UUID clinicId);

    @Modifying
    @Query(value = """
            UPDATE prescription p SET status = 'COMPLETED', version = p.version + 1, updated_at = now()
            FROM clinic c WHERE c.id = p.clinic_id AND p.status = 'ACTIVE'
              AND p.end_date < (now() AT TIME ZONE c.timezone)::date
            """, nativeQuery = true)
    int completeFinished();
}
