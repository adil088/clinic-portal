package com.medconnect.tenant.service;

import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.auth.entity.Role;
import com.medconnect.auth.service.UserService;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.util.PhoneUtil;
import com.medconnect.tenant.dto.TenantDtos.ClinicDetails;
import com.medconnect.tenant.dto.TenantDtos.ClinicResponse;
import com.medconnect.tenant.dto.TenantDtos.OnboardClinicRequest;
import com.medconnect.tenant.entity.Clinic;
import com.medconnect.tenant.entity.ClinicSetting;
import com.medconnect.tenant.entity.ClinicStatus;
import com.medconnect.tenant.entity.Plan;
import com.medconnect.tenant.entity.Subscription;
import com.medconnect.tenant.repository.ClinicRepository;
import com.medconnect.tenant.repository.ClinicSettingRepository;
import com.medconnect.tenant.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClinicService {
    private static final String DEFAULT_ZONE = "Asia/Kolkata";
    private static final int TRIAL_DAYS = 30;

    private final ClinicRepository clinics;
    private final ClinicSettingRepository settings;
    private final SubscriptionRepository subscriptions;
    private final UserService userService;

    @Transactional
    @Audited(action = AuditAction.CREATE, entity = "CLINIC", id = "#result.id()")
    public ClinicResponse onboard(OnboardClinicRequest req) {
        Clinic clinic = new Clinic();
        apply(clinic, req.clinic());
        clinics.saveAndFlush(clinic);

        ClinicSetting setting = new ClinicSetting();
        setting.setClinicId(clinic.getId());
        settings.save(setting);

        Subscription subscription = new Subscription();
        subscription.setClinicId(clinic.getId());
        subscription.setPlan(req.plan() == null ? Plan.TRIAL : req.plan());
        subscription.setStartsOn(LocalDate.now(clinic.zone()));
        if (subscription.getPlan() == Plan.TRIAL) {
            subscription.setEndsOn(subscription.getStartsOn().plusDays(TRIAL_DAYS));
        }
        subscriptions.save(subscription);

        var admin = req.admin();
        userService.create(clinic.getId(), admin.fullName(), admin.email(), admin.phone(), admin.password(),
                Role.CLINIC_ADMIN);
        return ClinicResponse.of(clinic);
    }

    @Transactional(readOnly = true)
    public Page<ClinicResponse> list(Pageable pageable) {
        return clinics.findAll(pageable).map(ClinicResponse::of);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "CLINIC", id = "#id")
    public ClinicResponse setStatus(UUID id, ClinicStatus status) {
        Clinic clinic = get(id);
        clinic.setStatus(status);
        return ClinicResponse.of(clinic);
    }

    @Transactional
    @Audited(action = AuditAction.UPDATE, entity = "CLINIC", id = "#id")
    public ClinicResponse updateProfile(UUID id, ClinicDetails details) {
        Clinic clinic = get(id);
        apply(clinic, details);
        return ClinicResponse.of(clinic);
    }

    @Transactional(readOnly = true)
    public Clinic get(UUID id) {
        return clinics.findById(id).orElseThrow(() -> BusinessException.notFound("Clinic"));
    }

    @Transactional(readOnly = true)
    public boolean isActive(UUID id) {
        return clinics.existsByIdAndStatus(id, ClinicStatus.ACTIVE);
    }

    /** Next patient number of the clinic, e.g. CLN-000123. */
    @Transactional
    public String nextMrn(UUID clinicId) {
        return "CLN-%06d".formatted(clinics.incrementMrn(clinicId));
    }

    private static void apply(Clinic clinic, ClinicDetails d) {
        String zone = StringUtils.hasText(d.timezone()) ? d.timezone() : DEFAULT_ZONE;
        try {
            ZoneId.of(zone);
        } catch (DateTimeException e) {
            throw BusinessException.badRequest("Unknown timezone");
        }
        clinic.setName(d.name().trim());
        clinic.setType(d.type());
        clinic.setRegistrationNo(d.registrationNo());
        clinic.setPhone(StringUtils.hasText(d.phone()) ? PhoneUtil.normalizeContact(d.phone()) : null);
        clinic.setEmail(d.email());
        clinic.setAddressLine(d.addressLine());
        clinic.setCity(d.city());
        clinic.setState(d.state());
        clinic.setPincode(d.pincode());
        clinic.setTimezone(zone);
    }
}
