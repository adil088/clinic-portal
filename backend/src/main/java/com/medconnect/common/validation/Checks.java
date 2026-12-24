package com.medconnect.common.validation;

import com.medconnect.common.util.PhoneUtil;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * What a field may contain. Empty is fine for all of them: whether a field is required is a separate matter
 * (NotBlank). The portal checks the same while typing, see frontend/src/lib/rules.ts; change both together.
 */
public final class Checks {
    private static final String LATIN = "A-Za-z\\u00C0-\\u00D6\\u00D8-\\u00F6\\u00F8-\\u00FF";

    private Checks() {}

    /** Printed on prescriptions, so English letters; at least two. */
    @Pattern(regexp = "\\s*|(?=.*[" + LATIN + "].*[" + LATIN + "])[" + LATIN + " .'’/-]*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PersonName {
        String message() default "must be a name in English letters, without digits";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** City or state. */
    @Pattern(regexp = "[" + LATIN + " .,'’()&/-]*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PlaceName {
        String message() default "must be in English letters, without digits";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** The PDF font has only Latin letters; anything else would silently be missing on paper. */
    @Pattern(regexp = "[\\t\\n\\r\\x20-\\x7e\\u00A0-\\u00FF–—‘’“”•…]*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Printable {
        String message() default "must be in English letters";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Stricter than Email, which accepts a domain without a dot. */
    @Pattern(regexp = "\\s*|\\s*[\\x21-\\x3f\\x41-\\x7e]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}\\s*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface EmailAddress {
        String message() default "must be an email address like name@example.com";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Indian postal code. */
    @Pattern(regexp = "([1-9]\\d{5})?")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Pincode {
        String message() default "must be 6 digits and not start with 0";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Of a doctor or a clinic, like MH-12345. */
    @Pattern(regexp = "\\s*|(?=.*\\d)[A-Za-z0-9 ./()&-]*")
    @ReportAsSingleViolation
    @Constraint(validatedBy = {})
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface RegistrationNumber {
        String message() default "must contain a digit, and only letters, digits and . / ( ) & -";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Indian mobile number, or also a landline with its area code. */
    @Constraint(validatedBy = PhoneCheck.class)
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Phone {
        boolean landline() default false;

        String message() default "must be a 10-digit Indian mobile number";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Not in the future and at most 120 years ago. */
    @Constraint(validatedBy = BirthDateCheck.class)
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface BirthDate {
        String message() default "must not be in the future or more than 120 years ago";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    /** Like 120/80, with the larger number first. */
    @Constraint(validatedBy = BloodPressureCheck.class)
    @Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface BloodPressure {
        String message() default "must be like 120/80, with the larger number first";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    public static class PhoneCheck implements ConstraintValidator<Phone, String> {
        private boolean landline;

        @Override
        public void initialize(Phone phone) {
            landline = phone.landline();
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null || value.isBlank() || PhoneUtil.isMobile(value)) return true;
            if (!landline) return false;
            if (PhoneUtil.isContact(value)) return true;
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate("must have 10 digits; a landline needs its area code")
                    .addConstraintViolation();
            return false;
        }
    }

    public static class BirthDateCheck implements ConstraintValidator<BirthDate, LocalDate> {
        /** The server's clock runs on UTC, where a baby born this morning in India would be born tomorrow. */
        private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

        @Override
        public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
            LocalDate today = LocalDate.now(INDIA);
            return value == null || !value.isAfter(today) && !value.isBefore(today.minusYears(120));
        }
    }

    public static class BloodPressureCheck implements ConstraintValidator<BloodPressure, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null) return true;
            if (!value.matches("\\d{2,3}/\\d{2,3}")) return false;
            String[] parts = value.split("/");
            int upper = Integer.parseInt(parts[0]);
            int lower = Integer.parseInt(parts[1]);
            return upper <= 300 && lower >= 20 && lower < upper;
        }
    }
}
