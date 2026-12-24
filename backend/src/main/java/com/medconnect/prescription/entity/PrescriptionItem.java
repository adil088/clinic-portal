package com.medconnect.prescription.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "prescription_item")
@Getter
@Setter
public class PrescriptionItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Prescription prescription;
    private Long medicineId;
    /** Snapshot, so later edits of the master list do not change history. */
    private String medicineName;
    private String dosage;
    private String frequency;
    @Enumerated(EnumType.STRING)
    private MedicineTiming timing;
    private int durationDays;
    private Integer quantity;
    private String instructions;
}
