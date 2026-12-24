package com.medconnect.common.entity;

import com.medconnect.common.tenant.TenantContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.util.UUID;

/** applyToLoadByKey makes the filter cover findById too, not just queries. */
@MappedSuperclass
@FilterDef(name = TenantAwareEntity.FILTER, applyToLoadByKey = true,
        parameters = @ParamDef(name = "clinicId", type = UUID.class))
@Filter(name = TenantAwareEntity.FILTER, condition = "clinic_id = :clinicId")
@Getter
@Setter
public abstract class TenantAwareEntity extends BaseEntity {
    public static final String FILTER = "tenantFilter";

    @Column(name = "clinic_id", nullable = false, updatable = false)
    private UUID clinicId;

    @PrePersist
    void assignTenant() {
        if (clinicId == null) clinicId = TenantContext.requireClinicId();
    }
}
