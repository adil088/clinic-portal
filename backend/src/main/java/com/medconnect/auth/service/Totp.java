package com.medconnect.auth.service;

import org.apache.commons.codec.binary.Base32;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.OptionalLong;

/** Time-based codes (RFC 6238) with the only settings every authenticator app supports: SHA-1, 6 digits, 30 seconds. */
public final class Totp {
    private static final int STEP_SECONDS = 30;

    private Totp() {}

    public static long step(Instant time) {
        return time.getEpochSecond() / STEP_SECONDS;
    }

    public static String code(String base32Secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(new Base32().decode(base32Secret), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int number = ByteBuffer.wrap(hash, offset, Integer.BYTES).getInt() & Integer.MAX_VALUE;
            return "%06d".formatted(number % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The step the code belongs to. One step either way is accepted, for slow typing and inexact phone clocks. */
    static OptionalLong matchingStep(String base32Secret, String code, Instant now) {
        for (long step = step(now) - 1; step <= step(now) + 1; step++) {
            if (MessageDigest.isEqual(code(base32Secret, step).getBytes(), code.getBytes())) return OptionalLong.of(step);
        }
        return OptionalLong.empty();
    }
}
