package com.medconnect.visit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.common.config.CacheConfig;
import com.medconnect.common.exception.BusinessException;
import com.medconnect.common.util.SearchUtil;
import com.medconnect.visit.dto.VisitDtos.DiseaseResponse;
import com.medconnect.visit.entity.Disease;
import com.medconnect.visit.repository.DiseaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DiseaseService {
    private static final String CACHE = "diseases";

    private final DiseaseRepository diseases;
    private final JdbcTemplate jdbc;

    @Configuration
    static class Cache {
        @Bean
        RedisCacheManagerBuilderCustomizer diseaseCache(ObjectMapper mapper) {
            return CacheConfig.listCache(CACHE, DiseaseResponse.class, Duration.ofHours(1), mapper);
        }
    }

    @Cacheable(cacheNames = CACHE, key = "#q.trim().toLowerCase()")
    public List<DiseaseResponse> search(String q) {
        String query = SearchUtil.prefixTsQuery(q);
        if (query.isEmpty()) return List.of();
        return jdbc.query("""
                SELECT id, icd10_code, name, category FROM disease_master
                WHERE to_tsvector('simple', name || ' ' || coalesce(icd10_code, '')) @@ to_tsquery('simple', ?)
                ORDER BY length(name), name LIMIT 20
                """, (rs, i) -> new DiseaseResponse(rs.getLong("id"), rs.getString("icd10_code"),
                rs.getString("name"), rs.getString("category")), query);
    }

    @Transactional(readOnly = true)
    public Disease get(Long id) {
        return diseases.findById(id).orElseThrow(() -> BusinessException.badRequest("Unknown disease id " + id));
    }
}
