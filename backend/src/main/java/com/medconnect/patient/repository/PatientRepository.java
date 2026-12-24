package com.medconnect.patient.repository;

import com.medconnect.patient.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    @Query("select p from Patient p where p.phone = :phone and lower(p.fullName) = lower(:name) order by p.createdAt")
    List<Patient> findByPhoneAndName(String phone, String name);

    /** Held until commit, so two parallel registrations of one person cannot create duplicates. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:phone, 0))) l", nativeQuery = true)
    int lockPhone(String phone);
}
