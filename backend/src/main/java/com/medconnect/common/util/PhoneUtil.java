package com.medconnect.common.util;

import com.medconnect.common.exception.BusinessException;

public final class PhoneUtil {
    private PhoneUtil() {}

    /** Accepts "+91 98765 43210", "09876543210" or "9876543210" and returns "+919876543210". */
    public static String normalize(String input) {
        return e164(input, "[6-9]\\d{9}", "Enter a 10-digit Indian mobile number");
    }

    /** Also accepts landlines with their area code, e.g. "020 2553 1234". Not for numbers that get messages. */
    public static String normalizeContact(String input) {
        return e164(input, "[1-9]\\d{9}", "Phone number is not valid; a landline needs its area code");
    }

    public static boolean isMobile(String input) {
        return digits(input).matches("[6-9]\\d{9}");
    }

    public static boolean isContact(String input) {
        return digits(input).matches("[1-9]\\d{9}");
    }

    private static String e164(String input, String pattern, String message) {
        if (input == null) throw BusinessException.badRequest("Phone number is required");
        String digits = digits(input);
        if (!digits.matches(pattern)) throw BusinessException.badRequest(message);
        return "+91" + digits;
    }

    /** The ten digits, if it is an Indian number; otherwise something that matches no pattern above. */
    private static String digits(String input) {
        return input.replaceAll("[\\s()\\-.]", "").replaceFirst("^(\\+91|0091|91|0)(?=\\d{10}$)", "");
    }

    /** +919876543210 becomes +91******3210; the only form allowed in logs. */
    public static String mask(String phone) {
        if (phone == null || phone.length() < 8) return "***";
        return phone.substring(0, 3) + "******" + phone.substring(phone.length() - 4);
    }
}
