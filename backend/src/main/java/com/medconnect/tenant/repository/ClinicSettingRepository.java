package com.medconnect.tenant.repository;

import com.medconnect.tenant.entity.ClinicSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ClinicSettingRepository extends JpaRepository<ClinicSetting, UUID> {}
