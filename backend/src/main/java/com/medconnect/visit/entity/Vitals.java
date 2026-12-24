package com.medconnect.visit.entity;

import com.medconnect.common.validation.Checks.BloodPressure;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

/** Limits only catch typing mistakes; they are not clinical ranges. */
public record Vitals(@BloodPressure String bp,
                     @Min(20) @Max(300) Integer pulse,
                     @DecimalMin("80") @DecimalMax("115") @Digits(integer = 3, fraction = 1) BigDecimal tempF,
                     @DecimalMin("0.3") @DecimalMax("400") @Digits(integer = 3, fraction = 3) BigDecimal weightKg,
                     @Min(30) @Max(100) Integer spo2) {}
