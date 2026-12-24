package com.medconnect.common.util;

import com.medconnect.common.exception.BusinessException;

public final class PhoneUtil {
    private PhoneUtil() {}

    /** Accepts "+91 98765 43210", "09876543210" or "9876543210" and returns E.164. Bare numbers are Indian. */
    public static String normalize(String input) {
        String s = toE164(input, "Phone number is not valid");
        if (s.startsWith("+91") && !s.matches("\\+91[6-9]\\d{9}")) throw invalid("Phone number is not valid");
        return s;
    }

    /** Also accepts Indian landlines with their area code, e.g. "020 2553 1234". Not for numbers that get messages. */
    public static String normalizeContact(String input) {
        return toE164(input, "Phone number is not valid; a landline needs its area code");
    }

    private static String toE164(String input, String message) {
        if (input == null) throw invalid("Phone number is required");
        String s = input.replaceAll("[\\s()\\-.]", "");
        if (s.startsWith("00")) s = "+" + s.substring(2);
        if (!s.startsWith("+")) {
            if (s.matches("0\\d{10}")) s = s.substring(1);
            s = s.matches("91\\d{10}") ? "+" + s : "+91" + s;
        }
        boolean valid = s.startsWith("+91") ? s.matches("\\+91[1-9]\\d{9}") : s.matches("\\+[1-9]\\d{7,14}");
        if (!valid) throw invalid(message);
        return s;
    }

    private static BusinessException invalid(String message) {
        return BusinessException.badRequest(message);
    }

    /** +919876543210 becomes +91******3210; the only form allowed in logs. */
    public static String mask(String phone) {
        if (phone == null || phone.length() < 8) return "***";
        return phone.substring(0, 3) + "******" + phone.substring(phone.length() - 4);
    }
}
