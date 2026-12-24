package com.medconnect.prescription.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;

@Component
public class EndDateCalculator {
    /** Last day on which any medicine is taken: a 20-day course starting 1 Dec ends 20 Dec. */
    public LocalDate calculate(LocalDate startDate, Collection<Integer> durationDays) {
        int longest = durationDays.stream().mapToInt(Integer::intValue).max()
                .orElseThrow(() -> new IllegalArgumentException("A prescription needs at least one medicine"));
        if (longest < 1) throw new IllegalArgumentException("Duration must be at least one day");
        return startDate.plusDays(longest - 1L);
    }
}
