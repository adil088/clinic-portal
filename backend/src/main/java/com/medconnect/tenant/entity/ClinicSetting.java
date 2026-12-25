package com.medconnect.tenant.entity;

import com.medconnect.notification.Channel;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "clinic_setting")
@Getter
@Setter
public class ClinicSetting {
    @Id
    private UUID clinicId;
    private int reminderDaysBefore = 2;
    private int reminderSendHour = 10;
    private int quietHoursStart = 20;
    private int quietHoursEnd = 9;
    /** When the reminder day has already passed (short course): false = send next day, true = no reminder. */
    private boolean skipPastReminders;
    /** Prescriptions and reminders to patients, through patientChannel. */
    private boolean messagesEnabled = true;
    /** EMAIL or WHATSAPP. */
    @Enumerated(EnumType.STRING)
    private Channel patientChannel = Channel.EMAIL;
    private boolean smsFallbackEnabled;
    private boolean includeDiagnosis;
    /** Set only when the clinic sends from its own number instead of the platform's. */
    private String whatsappPhoneNumberId;
    private String defaultLanguage = "en";
    @Version
    private Integer version;
}
