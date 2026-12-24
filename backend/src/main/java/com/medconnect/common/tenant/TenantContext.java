package com.medconnect.common.tenant;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Clinic the current thread works for: set from the JWT for requests, from the event for queue workers. */
public final class TenantContext {
    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {}

    public static Optional<UUID> clinicId() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static UUID requireClinicId() {
        return clinicId().orElseThrow(() -> new IllegalStateException("No clinic in the current context"));
    }

    public static void run(UUID clinicId, Runnable work) {
        call(clinicId, () -> {
            work.run();
            return null;
        });
    }

    public static <T> T call(UUID clinicId, Supplier<T> work) {
        UUID previous = CURRENT.get();
        set(clinicId);
        try {
            return work.get();
        } finally {
            set(previous);
        }
    }

    static void set(UUID clinicId) {
        if (clinicId == null) CURRENT.remove();
        else CURRENT.set(clinicId);
    }
}
