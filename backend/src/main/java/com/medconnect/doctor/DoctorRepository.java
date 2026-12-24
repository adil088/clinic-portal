package com.medconnect.doctor;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface DoctorRepository extends JpaRepository<Doctor, UUID> {
    @Query("select d.id from Doctor d where d.user.id = :userId")
    Optional<UUID> findIdByUserId(UUID userId);

    @Query("select d from Doctor d join fetch d.user where d.id = :id and :clinicId member of d.clinicIds")
    Optional<Doctor> findInClinic(UUID id, UUID clinicId);
}
