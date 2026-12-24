package com.medconnect.common.storage;

import java.time.Duration;

public interface StorageService {
    void put(String key, byte[] content, String contentType);

    byte[] get(String key);

    /** A link that works without credentials until it expires. */
    String presignedUrl(String key, Duration validFor);
}
