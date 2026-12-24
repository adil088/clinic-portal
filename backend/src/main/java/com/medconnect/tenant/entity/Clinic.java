package com.medconnect.tenant.entity;

import com.medconnect.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.ZoneId;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Entity
@Table(name = "clinic")
@Getter
@Setter
public class Clinic extends BaseEntity {
    private String name;
    @Enumerated(EnumType.STRING)
    private ClinicType type;
    private String registrationNo;
    private String phone;
    private String email;
    private String addressLine;
    private String city;
    private String state;
    private String pincode;
    private String timezone;
    @Enumerated(EnumType.STRING)
    private ClinicStatus status = ClinicStatus.ACTIVE;
    /** Only changed by ClinicRepository.incrementMrn, never through the entity. */
    @Column(updatable = false)
    private int lastMrn;

    public ZoneId zone() {
        return ZoneId.of(timezone);
    }

    public String fullAddress() {
        return Stream.of(addressLine, city, state, pincode)
                .filter(Objects::nonNull).filter(s -> !s.isBlank()).collect(Collectors.joining(", "));
    }
}
