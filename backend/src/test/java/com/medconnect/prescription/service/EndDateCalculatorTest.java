package com.medconnect.prescription.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EndDateCalculatorTest {
    private final EndDateCalculator calculator = new EndDateCalculator();

    @Test
    void longestMedicineDecides() {
        assertThat(calculator.calculate(LocalDate.of(2026, 12, 1), List.of(5, 20, 3)))
                .isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void oneDayCourseEndsOnTheSameDay() {
        var day = LocalDate.of(2026, 12, 1);
        assertThat(calculator.calculate(day, List.of(1))).isEqualTo(day);
    }

    @Test
    void crossesMonthEndsAndLeapDays() {
        assertThat(calculator.calculate(LocalDate.of(2028, 2, 27), List.of(4))).isEqualTo(LocalDate.of(2028, 3, 1));
        assertThat(calculator.calculate(LocalDate.of(2026, 12, 15), List.of(20))).isEqualTo(LocalDate.of(2027, 1, 3));
    }

    @Test
    void rejectsAnEmptyPrescription() {
        assertThatThrownBy(() -> calculator.calculate(LocalDate.now(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
