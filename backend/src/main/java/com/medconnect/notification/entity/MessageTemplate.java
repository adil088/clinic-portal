package com.medconnect.notification.entity;

import com.medconnect.notification.TemplateCode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(name = "message_template")
@Getter
public class MessageTemplate {
    @Id
    private Long id;
    @Enumerated(EnumType.STRING)
    private TemplateCode code;
    private String language;
    private String providerTemplate;
    private String subject;
    private String body;
    private String emailBody;
    private int paramCount;
}
