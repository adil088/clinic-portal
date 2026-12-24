package com.medconnect.reminder;

import com.medconnect.tenant.entity.ClinicSetting;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

/** Decides when a reminder goes out: the clinic's send hour, never in quiet hours, never in the past. */
@Component
public class ReminderPolicy {

    /** Empty when the day has already passed and the clinic prefers to skip such reminders. */
    public Optional<Instant> resolve(LocalDate dueDate, ClinicSetting setting, ZoneId zone, Instant now) {
        Instant planned = at(dueDate.minusDays(setting.getReminderDaysBefore()), setting, zone);
        if (planned.isAfter(now)) return Optional.of(planned);
        if (setting.isSkipPastReminders()) return Optional.empty();
        return Optional.of(at(LocalDate.ofInstant(now, zone).plusDays(1), setting, zone));
    }

    /** The same moment, or the end of quiet hours if it falls inside them. */
    public Instant outsideQuietHours(Instant moment, ClinicSetting setting, ZoneId zone) {
        return shift(moment.atZone(zone), setting).toInstant();
    }

    private static Instant at(LocalDate day, ClinicSetting setting, ZoneId zone) {
        return shift(day.atTime(setting.getReminderSendHour(), 0).atZone(zone), setting).toInstant();
    }

    private static ZonedDateTime shift(ZonedDateTime t, ClinicSetting s) {
        int hour = t.getHour();
        int start = s.getQuietHoursStart();
        int end = s.getQuietHoursEnd();
        boolean overnight = start > end;   // e.g. 20 to 9; equal hours mean no quiet time
        boolean quiet = overnight ? hour >= start || hour < end : hour >= start && hour < end;
        if (!quiet) return t;
        LocalDate day = overnight && hour >= start ? t.toLocalDate().plusDays(1) : t.toLocalDate();
        return day.atTime(end, 0).atZone(t.getZone());
    }
}
