package com.medconnect.reminder;

import com.medconnect.common.messaging.OutboxService;
import com.medconnect.common.messaging.Queues;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

import java.time.Clock;
import java.time.Duration;

/** Every minute, queues the reminders that are due. SKIP LOCKED keeps parallel instances apart. */
@Component
public class ReminderScheduler {
    private static final int BATCH = 500;

    private final ReminderRepository reminders;
    private final OutboxService outbox;
    private final Clock clock;

    public ReminderScheduler(ReminderRepository reminders, OutboxService outbox, Clock clock, MeterRegistry metrics) {
        this.reminders = reminders;
        this.outbox = outbox;
        this.clock = clock;
        Gauge.builder("reminders.overdue", () -> reminders.countOverdue(clock.instant().minus(Duration.ofMinutes(10))))
                .description("Pending reminders more than 10 minutes late").register(metrics);
    }

    @Scheduled(cron = "0 * * * * *")
    @SchedulerLock(name = "reminderDispatch", lockAtMostFor = "50s")
    @Transactional
    public void dispatchDue() {
        for (Reminder r : reminders.lockDueBatch(clock.instant(), BATCH)) {
            r.setStatus(ReminderStatus.QUEUED);
            outbox.record("REMINDER", r.getId(), Queues.REMINDER_DUE, new ReminderDueEvent(r.getId(), r.getClinicId()));
        }
    }
}
