package com.medconnect.notification.channel;

public record SendResult(boolean sent, boolean retryable, String providerMessageId, String errorCode,
                         String errorMessage) {
    public static SendResult ok(String providerMessageId) {
        return new SendResult(true, false, providerMessageId, null, null);
    }

    /** Worth trying again: network trouble, throttling, provider outage. */
    public static SendResult retry(String code, String message) {
        return new SendResult(false, true, null, code, message);
    }

    /** Will never work as is: bad number, unapproved template. */
    public static SendResult reject(String code, String message) {
        return new SendResult(false, false, null, code, message);
    }
}
