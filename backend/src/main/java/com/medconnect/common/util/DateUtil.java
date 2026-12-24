package com.medconnect.common.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class DateUtil {
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private DateUtil() {}

    public static String display(LocalDate date) {
        return DISPLAY.format(date);
    }
}
