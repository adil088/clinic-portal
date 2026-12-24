package com.medconnect.tenant.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.tenant.dto.TenantDtos.SettingsDto;
import com.medconnect.tenant.entity.ClinicSetting;
import com.medconnect.tenant.repository.ClinicSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClinicSettingService {
    private final ClinicSettingRepository settings;

    @Transactional(readOnly = true)
    public ClinicSetting get(UUID clinicId) {
        return settings.findById(clinicId).orElseThrow(() -> BusinessException.notFound("Clinic settings"));
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "CLINIC_SETTING", id = "#clinicId")
    public SettingsDto update(UUID clinicId, SettingsDto dto) {
        ClinicSetting s = get(clinicId);
        s.setReminderDaysBefore(dto.reminderDaysBefore());
        s.setReminderSendHour(dto.reminderSendHour());
        s.setQuietHoursStart(dto.quietHoursStart());
        s.setQuietHoursEnd(dto.quietHoursEnd());
        s.setSkipPastReminders(dto.skipPastReminders());
        s.setWhatsappEnabled(dto.whatsappEnabled());
        s.setSmsFallbackEnabled(dto.smsFallbackEnabled());
        s.setIncludeDiagnosis(dto.includeDiagnosis());
        s.setDefaultLanguage(dto.defaultLanguage());
        return SettingsDto.of(s);
    }
}
