package com.medconnect.patient.entity;

import com.medconnect.common.entity.BaseEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** The person, as one clinic knows them: another clinic has its own record of the same person. */
@Entity
@Table(name = "patient")
@Getter
@Setter
public class Patient extends BaseEntity {
    private String phone;
    private String email;
    private String fullName;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    private LocalDate dateOfBirth;
    private String bloodGroup;
    private String abhaId;
}
