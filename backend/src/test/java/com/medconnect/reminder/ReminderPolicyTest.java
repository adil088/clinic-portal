package com.medconnect.reminder;

import com.medconnect.tenant.entity.ClinicSetting;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderPolicyTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final ReminderPolicy policy = new ReminderPolicy();
    private final ClinicSetting setting = new ClinicSetting();   // 2 days before, 10:00, quiet 20 to 9

    private static Instant ist(String local) {
        return LocalDateTime.parse(local).atZone(IST).toInstant();
    }

    private Instant resolve(String dueDate, String now) {
        return policy.resolve(LocalDate.parse(dueDate), setting, IST, ist(now)).orElse(null);
    }

    @Test
    void twentyDayCourseIsRemindedOnDayEighteen() {
        assertThat(resolve("2026-12-20", "2026-12-01T11:00")).isEqualTo(ist("2026-12-18T10:00"));
    }

    @Test
    void shortCourseIsRemindedTheNextDay() {
        assertThat(resolve("2026-12-02", "2026-12-01T11:00")).isEqualTo(ist("2026-12-02T10:00"));
        assertThat(resolve("2026-12-01", "2026-12-01T11:00")).isEqualTo(ist("2026-12-02T10:00"));
    }

    @Test
    void shortCourseIsSkippedIfTheClinicSaysSo() {
        setting.setSkipPastReminders(true);
        assertThat(resolve("2026-12-02", "2026-12-01T11:00")).isNull();
    }

    @Test
    void reminderDayIsTodayButSendHourHasPassed() {
        assertThat(resolve("2026-12-03", "2026-12-01T09:59")).isEqualTo(ist("2026-12-01T10:00"));
        assertThat(resolve("2026-12-03", "2026-12-01T10:00")).isEqualTo(ist("2026-12-02T10:00"));
    }

    @Test
    void sendHourInsideQuietHoursMovesToTheirEnd() {
        setting.setReminderSendHour(6);
        assertThat(resolve("2026-12-20", "2026-12-01T11:00")).isEqualTo(ist("2026-12-18T09:00"));
        setting.setReminderSendHour(21);
        assertThat(resolve("2026-12-20", "2026-12-01T11:00")).isEqualTo(ist("2026-12-19T09:00"));
    }

    @Test
    void usesTheClinicsDayNotTheServers() {
        // 01:00 on 2 Dec in India is still 1 Dec in UTC
        assertThat(resolve("2026-12-02", "2026-12-02T01:00")).isEqualTo(ist("2026-12-03T10:00"));
    }

    @Test
    void quietHourEdges() {
        assertThat(policy.outsideQuietHours(ist("2026-12-01T19:59"), setting, IST)).isEqualTo(ist("2026-12-01T19:59"));
        assertThat(policy.outsideQuietHours(ist("2026-12-01T20:00"), setting, IST)).isEqualTo(ist("2026-12-02T09:00"));
        assertThat(policy.outsideQuietHours(ist("2026-12-01T08:59"), setting, IST)).isEqualTo(ist("2026-12-01T09:00"));
        assertThat(policy.outsideQuietHours(ist("2026-12-01T09:00"), setting, IST)).isEqualTo(ist("2026-12-01T09:00"));
    }

    @Test
    void daytimeAndDisabledQuietHours() {
        setting.setQuietHoursStart(13);
        setting.setQuietHoursEnd(15);
        assertThat(policy.outsideQuietHours(ist("2026-12-01T14:30"), setting, IST)).isEqualTo(ist("2026-12-01T15:00"));
        setting.setQuietHoursStart(0);
        setting.setQuietHoursEnd(0);
        assertThat(policy.outsideQuietHours(ist("2026-12-01T03:00"), setting, IST)).isEqualTo(ist("2026-12-01T03:00"));
    }
}
