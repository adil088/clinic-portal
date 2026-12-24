package com.medconnect.tenant.entity;

import com.medconnect.common.entity.TenantAwareEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "subscription")
@Getter
@Setter
public class Subscription extends TenantAwareEntity {
    @Enumerated(EnumType.STRING)
    private Plan plan;
    private String status = "ACTIVE";
    private LocalDate startsOn;
    private LocalDate endsOn;
}
