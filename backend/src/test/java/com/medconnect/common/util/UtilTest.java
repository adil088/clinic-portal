package com.medconnect.common.util;

import com.medconnect.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UtilTest {
    @ParameterizedTest
    @ValueSource(strings = {"9876543210", "09876543210", "919876543210", "+91 98765-43210", "0091 98765 43210"})
    void indianNumbersBecomeE164(String input) {
        assertThat(PhoneUtil.normalize(input)).isEqualTo("+919876543210");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "12345", "1234567890", "+91987654321", "phone", "+0123456789"})
    void invalidNumbersAreRejected(String input) {
        assertThatThrownBy(() -> PhoneUtil.normalize(input)).isInstanceOf(BusinessException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"020 2553 1234", "(020) 2553-1234", "2025531234", "+91 20 2553 1234"})
    void landlinesAreOnlyContactNumbers(String input) {
        assertThat(PhoneUtil.normalizeContact(input)).isEqualTo("+912025531234");
        assertThatThrownBy(() -> PhoneUtil.normalize(input)).isInstanceOf(BusinessException.class);
    }

    @Test
    void contactNumbersCanBeMobileButNeedAnAreaCode() {
        assertThat(PhoneUtil.normalizeContact("98765 43210")).isEqualTo("+919876543210");
        assertThatThrownBy(() -> PhoneUtil.normalizeContact("2553 1234")).hasMessageContaining("area code");
    }

    @Test
    void foreignNumbersAndMasking() {
        assertThat(PhoneUtil.normalize("+44 7700 900123")).isEqualTo("+447700900123");
        assertThat(PhoneUtil.mask("+919876543210")).isEqualTo("+91******3210");
    }

    @Test
    void doctorPrefixIsRemovedOnce() {
        assertThat(NameUtil.withoutDoctorPrefix("Dr. Asha Mehta")).isEqualTo("Asha Mehta");
        assertThat(NameUtil.withoutDoctorPrefix("dr Asha")).isEqualTo("Asha");
        assertThat(NameUtil.withoutDoctorPrefix("Drishti Rao")).isEqualTo("Drishti Rao");
    }

    @Test
    void searchInputCannotInjectOperators() {
        assertThat(SearchUtil.prefixTsQuery("Crocin 5")).isEqualTo("'crocin':* & '5':*");
        assertThat(SearchUtil.prefixTsQuery("j06.9")).isEqualTo("'j06.9':*");
        assertThat(SearchUtil.prefixTsQuery("a' | !b:*")).isEqualTo("'a':* & 'b':*");
        assertThat(SearchUtil.prefixTsQuery(" & | ")).isEmpty();
        assertThat(SearchUtil.likeContains("50%_!")).isEqualTo("%50!%!_!!%");
    }
}
