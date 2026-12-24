package com.medconnect.prescription.repository;

import com.medconnect.prescription.entity.Medicine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {
    @Query("select m from Medicine m where m.id = :id and (m.clinicId is null or m.clinicId = :clinicId)")
    Optional<Medicine> findVisible(Long id, UUID clinicId);
}
