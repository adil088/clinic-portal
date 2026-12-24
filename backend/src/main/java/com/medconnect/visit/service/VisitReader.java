package com.medconnect.visit.service;

import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.visit.entity.Visit;
import com.medconnect.visit.entity.VisitStatus;
import com.medconnect.visit.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Read access to visits for other modules. */
@Service
@RequiredArgsConstructor
public class VisitReader {
    private final VisitRepository visits;

    @Transactional(readOnly = true)
    public Visit get(UUID id) {
        return visits.findByIdAndClinicId(id, TenantContext.requireClinicId())
                .orElseThrow(() -> BusinessException.notFound("Visit"));
    }

    /** Holds the visit until commit, so that parallel events and edits of one visit run one after the other. */
    @Transactional
    public Visit lock(UUID id) {
        return visits.lock(id, TenantContext.requireClinicId())
                .orElseThrow(() -> BusinessException.notFound("Visit"));
    }

    /** True if the patient has already come back to the same doctor after this visit. */
    @Transactional(readOnly = true)
    public boolean hasLaterVisit(Visit visit) {
        return visits.existsByClinicIdAndPatientIdAndDoctorIdAndStatusAndVisitDateAfter(visit.getClinicId(),
                visit.getPatient().getId(), visit.getDoctor().getId(), VisitStatus.COMPLETED, visit.getVisitDate());
    }
}
