package com.medconnect.common.util;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class SearchUtil {
    private static final int MAX_LENGTH = 100;

    private SearchUtil() {}

    /** Searches are cached by their text, so it must not be endless. */
    public static String shorten(String input) {
        return input.length() <= MAX_LENGTH ? input : input.substring(0, MAX_LENGTH);
    }

    /** "Crocin 5" becomes 'crocin':* & '5':* ; empty when the input has no letters or digits. */
    public static String prefixTsQuery(String input) {
        return Arrays.stream(input.toLowerCase().split("[^\\p{L}\\p{M}\\p{N}.]+"))
                .map(t -> t.replaceAll("^\\.+|\\.+$", ""))
                .filter(t -> !t.isEmpty()).limit(6)
                .map(t -> "'" + t + "':*").collect(Collectors.joining(" & "));
    }

    /** Lower-case "contains" pattern with the user's own wildcards escaped by '!'. */
    public static String likeContains(String input) {
        return "%" + input.trim().toLowerCase().replaceAll("([!%_])", "!$1") + "%";
    }
}
