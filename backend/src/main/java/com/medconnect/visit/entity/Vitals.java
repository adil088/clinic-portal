package com.medconnect.visit.entity;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/** Limits only catch typing mistakes; they are not clinical ranges. */
public record Vitals(@Pattern(regexp = "\\d{2,3}/\\d{2,3}", message = "must be like 120/80") String bp,
                     @Min(0) @Max(400) Integer pulse,
                     @DecimalMin("70") @DecimalMax("115") BigDecimal tempF,
                     @DecimalMin("0.2") @DecimalMax("500") BigDecimal weightKg,
                     @Min(0) @Max(100) Integer spo2) {}
