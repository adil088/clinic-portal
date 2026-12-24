package com.medconnect.patient.repository;

import com.medconnect.patient.entity.ClinicPatient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClinicPatientRepository extends JpaRepository<ClinicPatient, UUID> {
    @Query("select cp from ClinicPatient cp join fetch cp.patient p where cp.clinicId = :clinicId and p.id = :patientId")
    Optional<ClinicPatient> find(UUID clinicId, UUID patientId);

    /** Only this clinic's patients: a record shared between clinics could be read and changed by both. */
    @Query("""
            select cp from ClinicPatient cp join fetch cp.patient p
            where cp.clinicId = :clinicId and p.phone = :phone and lower(p.fullName) = lower(:name)
            order by p.createdAt
            """)
    List<ClinicPatient> findByPhoneAndName(UUID clinicId, String phone, String name);

    /** Empty phone or a "%" name pattern means "any". */
    @Query(value = """
            select cp from ClinicPatient cp join fetch cp.patient p
            where cp.clinicId = :clinicId and (:phone = '' or p.phone = :phone)
              and lower(p.fullName) like :namePattern escape '!'
            order by p.fullName, cp.id
            """, countQuery = """
            select count(cp) from ClinicPatient cp join cp.patient p
            where cp.clinicId = :clinicId and (:phone = '' or p.phone = :phone)
              and lower(p.fullName) like :namePattern escape '!'
            """)
    Page<ClinicPatient> search(UUID clinicId, String phone, String namePattern, Pageable pageable);

    /** Crosses clinics on purpose: STOP applies to the phone number. Call without a tenant context. */
    @Query("select cp from ClinicPatient cp join fetch cp.patient p where p.phone = :phone")
    List<ClinicPatient> findAllByPhone(String phone);
}
