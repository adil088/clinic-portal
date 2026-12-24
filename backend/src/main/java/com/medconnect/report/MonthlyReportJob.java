package com.medconnect.report;

import com.medconnect.common.messaging.OutboxService;
import com.medconnect.common.messaging.Queues;
import com.medconnect.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

/** Queues one command per doctor and clinic, so workers build the reports in parallel. */
@Component
@RequiredArgsConstructor
public class MonthlyReportJob {
    private static final String ZONE = "Asia/Kolkata";

    private final JdbcTemplate jdbc;
    private final OutboxService outbox;
    private final ReportService reportService;
    private final Clock clock;

    @Scheduled(cron = "0 0 6 1 * *", zone = ZONE)
    @SchedulerLock(name = "monthlyReport", lockAtLeastFor = "1m")
    @Transactional
    public void queueLastMonth() {
        LocalDate month = YearMonth.now(clock.withZone(ZoneId.of(ZONE))).minusMonths(1).atDay(1);
        jdbc.query("""
                SELECT dc.clinic_id, dc.doctor_id FROM doctor_clinic dc
                JOIN clinic c ON c.id = dc.clinic_id AND c.status = 'ACTIVE'
                JOIN doctor d ON d.id = dc.doctor_id JOIN app_user u ON u.id = d.user_id AND u.status = 'ACTIVE'
                """, (rs, i) -> new GenerateReportCommand(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), month))
                .forEach(c -> outbox.record("REPORT", c.doctorId(), Queues.REPORT_GENERATE, c));
    }

    @RabbitListener(queues = Queues.REPORT_GENERATE)
    public void generate(GenerateReportCommand command) {
        TenantContext.run(command.clinicId(), () ->
                reportService.generateAndSend(command.doctorId(), YearMonth.from(command.month())));
    }
}
