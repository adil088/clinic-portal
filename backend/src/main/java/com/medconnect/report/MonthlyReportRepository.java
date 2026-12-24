package com.medconnect.report;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface MonthlyReportRepository extends JpaRepository<MonthlyReport, UUID> {
    Optional<MonthlyReport> findByClinicIdAndDoctorIdAndReportMonth(UUID clinicId, UUID doctorId, LocalDate month);
}
