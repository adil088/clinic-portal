package com.medconnect.common.tenant;

import com.medconnect.common.entity.TenantAwareEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Turns on the clinic_id filter before every repository call. It does not reach native queries or
 * JdbcTemplate, so those must always name clinic_id themselves.
 */
@Aspect
@Component
@RequiredArgsConstructor
public class TenantHibernateFilterAspect {
    private final EntityManager entityManager;

    // target(): the repositories' factory beans share the name pattern but touch no data
    @Before("bean(*Repository) && target(org.springframework.data.repository.Repository)")
    public void enableTenantFilter() {
        UUID clinicId = TenantContext.clinicId().orElse(null);
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            // Without a transaction every repository call gets its own session and the filter would be lost.
            if (clinicId != null) throw new IllegalStateException("Tenant data must be accessed inside a transaction");
            return;
        }
        Session session = entityManager.unwrap(Session.class);
        if (clinicId == null) session.disableFilter(TenantAwareEntity.FILTER);
        else session.enableFilter(TenantAwareEntity.FILTER).setParameter("clinicId", clinicId);
    }
}
