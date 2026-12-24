package com.medconnect.prescription.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.audit.AuditAction;
import com.medconnect.audit.Audited;
import com.medconnect.common.config.CacheConfig;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.common.util.SearchUtil;
import com.medconnect.prescription.dto.PrescriptionDtos.MedicineRequest;
import com.medconnect.prescription.dto.PrescriptionDtos.MedicineResponse;
import com.medconnect.prescription.entity.Medicine;
import com.medconnect.prescription.repository.MedicineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MedicineService {
    private static final String CACHE = "medicines";

    private final MedicineRepository medicines;
    private final JdbcTemplate jdbc;

    @Configuration
    static class Cache {
        @Bean
        RedisCacheManagerBuilderCustomizer medicineCache(ObjectMapper mapper) {
            return CacheConfig.listCache(CACHE, MedicineResponse.class, Duration.ofMinutes(10), mapper);
        }
    }

    /** Global list plus the clinic's own medicines; the clinic is part of the cache key. */
    @Cacheable(cacheNames = CACHE, key = "#clinicId + ':' + #q.trim().toLowerCase()")
    public List<MedicineResponse> search(UUID clinicId, String q) {
        String query = SearchUtil.prefixTsQuery(q);
        if (query.isEmpty()) return List.of();
        return jdbc.query("""
                SELECT id, clinic_id, brand_name, generic_name, form, strength FROM medicine_master
                WHERE (clinic_id IS NULL OR clinic_id = ?)
                  AND to_tsvector('simple', brand_name || ' ' || coalesce(generic_name, '')) @@ to_tsquery('simple', ?)
                ORDER BY brand_name, strength LIMIT 20
                """, (rs, i) -> new MedicineResponse(rs.getLong("id"), rs.getString("brand_name"),
                rs.getString("generic_name"), rs.getString("form"), rs.getString("strength"),
                rs.getObject("clinic_id") != null), clinicId, query);
    }

    @Transactional
    @CacheEvict(cacheNames = CACHE, allEntries = true)
    @Audited(action = AuditAction.CREATE, entity = "MEDICINE", id = "#result.id()")
    public MedicineResponse addCustom(MedicineRequest req) {
        Medicine m = new Medicine();
        m.setClinicId(TenantContext.requireClinicId());
        m.setBrandName(req.brandName().trim());
        m.setGenericName(req.genericName());
        m.setForm(req.form());
        m.setStrength(req.strength());
        m.setManufacturer(req.manufacturer());
        medicines.save(m);
        return new MedicineResponse(m.getId(), m.getBrandName(), m.getGenericName(), m.getForm(), m.getStrength(), true);
    }

    @Transactional(readOnly = true)
    public Medicine get(Long id) {
        return medicines.findVisible(id, TenantContext.requireClinicId())
                .orElseThrow(() -> BusinessException.badRequest("Unknown medicine id " + id));
    }
}
