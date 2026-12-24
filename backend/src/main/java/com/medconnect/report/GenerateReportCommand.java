package com.medconnect.report;

import java.time.LocalDate;
import java.util.UUID;

public record GenerateReportCommand(UUID clinicId, UUID doctorId, LocalDate month) {}
