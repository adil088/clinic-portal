package com.medconnect.common.util;

public final class NameUtil {
    private NameUtil() {}

    /** Templates already say "Dr.", so a name saved as "Dr. Mehta" must not print it twice. */
    public static String withoutDoctorPrefix(String name) {
        return name.replaceFirst("(?i)^dr(\\.\\s*|\\s+)", "");
    }
}
