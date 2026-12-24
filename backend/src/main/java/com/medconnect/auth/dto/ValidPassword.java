package com.medconnect.auth.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Size;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Upper bound because BCrypt only accepts 72 bytes. */
@Size(min = 10, max = 64)
@jakarta.validation.constraints.Pattern(regexp = "\\p{ASCII}*")
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {
    String message() default "must be 10 to 64 characters, without accents or emoji";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
