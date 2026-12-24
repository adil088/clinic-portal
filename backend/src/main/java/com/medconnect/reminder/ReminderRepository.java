package com.medconnect.reminder;

import com.medconnect.reminder.ReminderDtos.ReminderResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {
    String RESPONSE = """
            select new com.medconnect.reminder.ReminderDtos$ReminderResponse(r.id, p.id, p.fullName, p.phone,
                d.id, u.fullName, r.visitId, r.type, r.dueDate, r.scheduledAt, r.status, r.sentAt, r.cancelReason)
            from Reminder r join Patient p on p.id = r.patientId join Doctor d on d.id = r.doctorId join d.user u
            """;

    @Query(value = """
            SELECT * FROM reminder WHERE status = 'PENDING' AND scheduled_at <= :now
            ORDER BY scheduled_at LIMIT :limit FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Reminder> lockDueBatch(Instant now, int limit);

    @Query("select count(r) from Reminder r where r.status = com.medconnect.reminder.ReminderStatus.PENDING and r.scheduledAt < :before")
    long countOverdue(Instant before);

    Optional<Reminder> findByIdAndClinicId(UUID id, UUID clinicId);

    List<Reminder> findByVisitIdAndClinicIdAndType(UUID visitId, UUID clinicId, ReminderType type);

    @Query(value = RESPONSE + """
            where r.clinicId = :clinicId and r.status in :statuses and r.scheduledAt >= :from and r.scheduledAt < :to
            order by r.scheduledAt, r.id
            """, countQuery = """
            select count(r) from Reminder r
            where r.clinicId = :clinicId and r.status in :statuses and r.scheduledAt >= :from and r.scheduledAt < :to
            """)
    Page<ReminderResponse> list(UUID clinicId, Collection<ReminderStatus> statuses, Instant from, Instant to,
                                Pageable pageable);

    @Query(RESPONSE + " where r.id = :id and r.clinicId = :clinicId")
    ReminderResponse response(UUID id, UUID clinicId);

    /** Newest first; crosses clinics because a plain "1" does not say which clinic it is for. */
    @Query("""
            select r from Reminder r join Patient p on p.id = r.patientId
            where p.phone = :phone and r.sentAt > :since and r.status in :statuses order by r.sentAt desc
            """)
    List<Reminder> findRecentlySent(String phone, Instant since, Collection<ReminderStatus> statuses,
                                    Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("""
            update versioned Reminder r set r.status = com.medconnect.reminder.ReminderStatus.CANCELLED,
                r.cancelReason = :reason
            where r.clinicId = :clinicId and r.patientId = :patientId and r.doctorId = :doctorId
              and r.type = com.medconnect.reminder.ReminderType.FOLLOW_UP_VISIT
              and r.status in (com.medconnect.reminder.ReminderStatus.PENDING,
                               com.medconnect.reminder.ReminderStatus.QUEUED)
            """)
    int cancelOpen(UUID clinicId, UUID patientId, UUID doctorId, String reason);
}
