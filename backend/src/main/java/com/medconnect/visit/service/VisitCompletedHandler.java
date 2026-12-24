package com.medconnect.visit.service;

import com.medconnect.common.messaging.Queues;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.prescription.service.PrescriptionService;
import com.medconnect.reminder.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Every step is idempotent, because the queue can deliver an event more than once. */
@Component
@RequiredArgsConstructor
public class VisitCompletedHandler {
    private final PrescriptionService prescriptionService;
    private final ReminderService reminderService;

    @RabbitListener(queues = Queues.VISIT_COMPLETED)
    public void handle(VisitCompletedEvent event) {
        TenantContext.run(event.clinicId(), () -> {
            reminderService.scheduleFollowUp(event.visitId());   // first, so a PDF problem cannot block it
            prescriptionService.shareCurrent(event.visitId());
        });
    }
}
