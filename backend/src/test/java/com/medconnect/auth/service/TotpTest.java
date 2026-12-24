package com.medconnect.auth.service;

import org.apache.commons.codec.binary.Base32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpTest {
    private static final String SECRET = new Base32().encodeToString("12345678901234567890".getBytes());

    @ParameterizedTest(name = "RFC 6238 at {0}")
    @CsvSource({"59,287082", "1111111109,081804", "1111111111,050471", "1234567890,005924", "2000000000,279037", "20000000000,353130"})
    void matchesTheStandard(long time, String code) {
        assertThat(Totp.code(SECRET, Totp.step(Instant.ofEpochSecond(time)))).isEqualTo(code);
    }

    @Test
    void acceptsOneStepEitherWay() {
        Instant now = Instant.ofEpochSecond(1_234_567_890);
        long step = Totp.step(now);
        for (int ahead = -1; ahead <= 1; ahead++) {
            assertThat(Totp.matchingStep(SECRET, Totp.code(SECRET, step + ahead), now)).hasValue(step + ahead);
        }
        assertThat(Totp.matchingStep(SECRET, Totp.code(SECRET, step - 2), now)).isEmpty();
        assertThat(Totp.matchingStep(SECRET, Totp.code(SECRET, step + 2), now)).isEmpty();
        assertThat(Totp.matchingStep(SECRET, "", now)).isEmpty();
    }
}
