package com.medconnect.visit.repository;

import com.medconnect.visit.entity.Disease;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiseaseRepository extends JpaRepository<Disease, Long> {}
