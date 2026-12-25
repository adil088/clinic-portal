package com.medconnect.visit.repository;

import com.medconnect.visit.entity.Visit;
import com.medconnect.visit.entity.VisitStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface VisitRepository extends JpaRepository<Visit, UUID> {
    Optional<Visit> findByIdAndClinicId(UUID id, UUID clinicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Visit v where v.id = :id and v.clinicId = :clinicId")
    Optional<Visit> lock(UUID id, UUID clinicId);

    Optional<Visit> findByDoctorIdAndRequestId(UUID doctorId, UUID requestId);

    Page<Visit> findByClinicIdAndPatientIdOrderByVisitDateDesc(UUID clinicId, UUID patientId, Pageable pageable);

    boolean existsByClinicIdAndPatientIdAndDoctorIdAndStatusAndVisitDateAfter(
            UUID clinicId, UUID patientId, UUID doctorId, VisitStatus status, Instant after);
}
