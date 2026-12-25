package com.medconnect.report;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ReportDtos {
    private ReportDtos() {}

    public record Count(String name, long count) {}

    public record DiagnosisCount(String name, long count, double sharePercent, long previousMonthCount) {}

    /** returnedPercent: reminded patients who came back within 7 days of the reminder. */
    public record FollowUps(long reminded, long delivered, long read, long returned, double returnedPercent) {}

    /** Messages to patients. delivered is known for WhatsApp only. */
    public record Messaging(long sent, long delivered, long failed, long skipped) {}

    /** newPatients: their first completed visit at the clinic was in this month. busiestWeekday is null without visits. */
    public record MonthlySummary(String month, long totalVisits, long uniquePatients, long newPatients,
                                 long returningPatients, long followUpVisits, double averageVisitsPerDay,
                                 String busiestWeekday, List<DiagnosisCount> topDiagnoses, List<Count> topMedicines,
                                 List<Count> ageBands, List<Count> genders, FollowUps followUps,
                                 @JsonAlias("whatsapp") Messaging messages,   // the name in reports saved earlier
                                 BigDecimal consultationFees) {}

    public record DoctorVisits(UUID doctorId, String doctorName, long visits, long uniquePatients, BigDecimal fees) {}

    public record ClinicSummary(LocalDate from, LocalDate to, long totalVisits, long uniquePatients,
                                List<DoctorVisits> doctors, List<Count> topDiagnoses, Messaging messages,
                                BigDecimal consultationFees) {}

    public record ReportFile(String fileName, String contentType, byte[] content) {}
}
