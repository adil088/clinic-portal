package com.medconnect.doctor;

import com.medconnect.auth.entity.AppUser;
import com.medconnect.common.entity.BaseEntity;
import com.medconnect.common.util.NameUtil;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "doctor")
@Getter
@Setter
public class Doctor extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    private String specialization;
    private String qualification;
    private String registrationNo;
    private String signatureKey;
    private BigDecimal consultationFee;

    @ElementCollection
    @CollectionTable(name = "doctor_clinic", joinColumns = @JoinColumn(name = "doctor_id"))
    @Column(name = "clinic_id")
    private Set<UUID> clinicIds = new HashSet<>();

    /** Name without a leading "Dr."; templates add it. */
    public String displayName() {
        return NameUtil.withoutDoctorPrefix(user.getFullName());
    }
}
