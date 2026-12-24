package com.medconnect.notification.repository;

import com.medconnect.notification.TemplateCode;
import com.medconnect.notification.entity.MessageTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MessageTemplateRepository extends JpaRepository<MessageTemplate, Long> {
    Optional<MessageTemplate> findByCodeAndLanguage(TemplateCode code, String language);
}
