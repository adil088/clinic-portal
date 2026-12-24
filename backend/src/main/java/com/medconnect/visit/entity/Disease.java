package com.medconnect.visit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(name = "disease_master")
@Getter
public class Disease {
    @Id
    private Long id;
    @Column(name = "icd10_code")
    private String icd10Code;
    private String name;
    private String category;
}
