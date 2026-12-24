package com.medconnect.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final JdbcTemplate jdbc;

    @Async
    public void record(UUID clinicId, UUID userId, AuditAction action, String entityType, String entityId, String ip) {
        try {
            jdbc.update("""
                    INSERT INTO audit_log (clinic_id, user_id, action, entity_type, entity_id, ip_address)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, clinicId, userId, action.name(), entityType, entityId, ip);
        } catch (DataAccessException e) {
            // keep the facts in the application log so the entry can be recovered
            log.error("Audit write failed: clinic={} user={} action={} entity={} id={} ip={}",
                    clinicId, userId, action, entityType, entityId, ip, e);
        }
    }
}
