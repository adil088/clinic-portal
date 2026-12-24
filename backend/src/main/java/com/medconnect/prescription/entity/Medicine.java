package com.medconnect.prescription.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "medicine_master")
@Getter
@Setter
public class Medicine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** null = global list */
    private UUID clinicId;
    private String brandName;
    private String genericName;
    private String form;
    private String strength;
    private String manufacturer;

    public String displayName() {
        return strength == null || brandName.contains(strength) ? brandName : brandName + " " + strength;
    }
}
