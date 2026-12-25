package com.medconnect.report;

import com.medconnect.tenant.service.ClinicSettingService;
import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.pdf.PdfRenderer;
import com.medconnect.common.storage.StorageService;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.doctor.Doctor;
import com.medconnect.doctor.DoctorService;
import com.medconnect.notification.Channel;
import com.medconnect.notification.ReferenceType;
import com.medconnect.notification.TemplateCode;
import com.medconnect.notification.service.NotificationRequest;
import com.medconnect.notification.service.NotificationService;
import com.medconnect.report.ReportDtos.ClinicSummary;
import com.medconnect.report.ReportDtos.MonthlySummary;
import com.medconnect.report.ReportDtos.ReportFile;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.service.ClinicService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportService {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MAX_CLINIC_DAYS = 366;

    private record Context(String doctorName, String doctorPhone, String doctorEmail, String clinicName,
                           java.time.ZoneId zone) {}

    private final ClinicSettingService settingService;
    private final MonthlyReportRepository reports;
    private final ReportQueries queries;
    private final DoctorService doctorService;
    private final ClinicService clinicService;
    private final NotificationService notificationService;
    private final PdfRenderer pdfRenderer;
    private final ReportExcelExporter excelExporter;
    private final StorageService storage;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** The stored snapshot for a finished month, live numbers otherwise. */
    @Audited(action = AuditAction.VIEW, entity = "MONTHLY_REPORT", id = "#doctorId")
    public MonthlySummary monthly(UUID doctorId, YearMonth month) {
        return load(doctorId, month, context(doctorId));
    }

    @Audited(action = AuditAction.EXPORT, entity = "MONTHLY_REPORT", id = "#doctorId")
    public ReportFile export(UUID doctorId, YearMonth month, String format) {
        Context context = context(doctorId);
        MonthlySummary summary = load(doctorId, month, context);
        String name = "report-" + month;
        return switch (format) {
            case "pdf" -> new ReportFile(name + ".pdf", "application/pdf", pdf(summary, month, context));
            case "xlsx" -> new ReportFile(name + ".xlsx", XLSX, excel(summary, context));
            default -> throw BusinessException.badRequest("format must be pdf or xlsx");
        };
    }

    /** "Regenerate" button: rebuilds the snapshot after late edits. */
    @Audited(action = AuditAction.UPDATE, entity = "MONTHLY_REPORT", id = "#doctorId")
    public MonthlySummary regenerate(UUID doctorId, YearMonth month) {
        Context context = context(doctorId);
        if (!month.isBefore(YearMonth.now(clock.withZone(context.zone())))) {
            throw BusinessException.badRequest("Only a finished month can be regenerated");
        }
        return generate(doctorId, month, context).getSummary();
    }

    /** Monthly job. The report id is the idempotency key, so a redelivered command sends nothing twice. */
    public void generateAndSend(UUID doctorId, YearMonth month) {
        Context context = context(doctorId);
        MonthlyReport report = generate(doctorId, month, context);
        MonthlySummary s = report.getSummary();
        if (s.totalVisits() == 0) return;
        List<String> params = List.of(context.doctorName(), MONTH.format(month), String.valueOf(s.uniquePatients()),
                String.valueOf(s.totalVisits()));
        tx.executeWithoutResult(status -> {
            if (context.doctorPhone() != null
                    && settingService.get(TenantContext.requireClinicId()).getPatientChannel() == Channel.WHATSAPP) {
                notify(report, Channel.WHATSAPP, context.doctorPhone(), params, month);
            }
            notify(report, Channel.EMAIL, context.doctorEmail(), params, month);
        });
    }

    @Audited(action = AuditAction.VIEW, entity = "CLINIC_REPORT")
    public ClinicSummary clinic(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || from.plusDays(MAX_CLINIC_DAYS).isBefore(to)) {
            throw BusinessException.badRequest("Give a period of at most one year");
        }
        UUID clinicId = TenantContext.requireClinicId();
        return queries.clinic(clinicId, from, to, clinicService.get(clinicId).zone());
    }

    private MonthlySummary load(UUID doctorId, YearMonth month, Context context) {
        UUID clinicId = TenantContext.requireClinicId();
        YearMonth current = YearMonth.now(clock.withZone(context.zone()));
        if (month.isAfter(current)) throw BusinessException.badRequest("This month has not started yet");
        MonthlySummary snapshot = month.equals(current) ? null : tx.execute(s -> reports
                .findByClinicIdAndDoctorIdAndReportMonth(clinicId, doctorId, month.atDay(1))
                .map(MonthlyReport::getSummary).orElse(null));
        return snapshot != null ? snapshot : queries.monthly(clinicId, doctorId, month, context.zone());
    }

    private MonthlyReport generate(UUID doctorId, YearMonth month, Context context) {
        UUID clinicId = TenantContext.requireClinicId();
        MonthlySummary summary = queries.monthly(clinicId, doctorId, month, context.zone());
        String prefix = "clinics/%s/reports/%s/%s".formatted(clinicId, doctorId, month);
        storage.put(prefix + ".pdf", pdf(summary, month, context), "application/pdf");
        storage.put(prefix + ".xlsx", excel(summary, context), XLSX);
        return tx.execute(s -> {
            MonthlyReport report = reports.findByClinicIdAndDoctorIdAndReportMonth(clinicId, doctorId, month.atDay(1))
                    .orElseGet(MonthlyReport::new);
            report.setClinicId(clinicId);
            report.setDoctorId(doctorId);
            report.setReportMonth(month.atDay(1));
            report.setSummary(summary);
            report.setPdfKey(prefix + ".pdf");
            report.setExcelKey(prefix + ".xlsx");
            report.setGeneratedAt(clock.instant());
            return reports.save(report);
        });
    }

    private void notify(MonthlyReport report, Channel channel, String recipient, List<String> params, YearMonth month) {
        notificationService.enqueue(new NotificationRequest(null, null, recipient, channel, TemplateCode.REPORT_READY,
                params, report.getPdfKey(), "report-" + month + ".pdf", ReferenceType.REPORT, report.getId(),
                "REPORT:" + report.getId() + ":" + channel));
    }

    private Context context(UUID doctorId) {
        return tx.execute(s -> {
            Clinic clinic = clinicService.get(TenantContext.requireClinicId());
            Doctor doctor = doctorService.getInClinic(doctorId, clinic.getId());
            return new Context(doctor.displayName(), doctor.getUser().getPhone(), doctor.getUser().getEmail(),
                    clinic.getName(), clinic.zone());
        });
    }

    private byte[] pdf(MonthlySummary summary, YearMonth month, Context context) {
        return pdfRenderer.render("monthly-report", Map.of("s", summary, "month", MONTH.format(month),
                "doctorName", context.doctorName(), "clinicName", context.clinicName()));
    }

    private byte[] excel(MonthlySummary summary, Context context) {
        return excelExporter.export(summary, context.doctorName(), context.clinicName());
    }
}
