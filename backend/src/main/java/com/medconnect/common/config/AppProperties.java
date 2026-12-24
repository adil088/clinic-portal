package com.medconnect.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties("app")
public record AppProperties(
        List<String> corsAllowedOrigins,
        @Valid @NotNull Security security,
        BootstrapAdmin bootstrapAdmin,
        @Valid @NotNull Storage storage,
        @Valid @NotNull Messaging messaging) {

    public record Security(@NotBlank String jwtSecret, @NotBlank String encryptionKey,
                           @NotNull Duration accessTokenTtl, @NotNull Duration refreshTokenTtl,
                           int maxLoginFailures, @NotNull Duration loginFailureWindow) {}

    public record BootstrapAdmin(String email, String password) {}

    public record Storage(@NotBlank String bucket, @NotBlank String region, String endpoint, String publicEndpoint,
                          String accessKey, String secretKey, boolean createBucket) {}

    public record Messaging(@NotBlank String provider, @NotBlank String emailFrom,
                            @NotEmpty List<Duration> retryDelays, int maxMessagesPerSecond,
                            @NotNull WhatsApp whatsapp) {}

    public record WhatsApp(String baseUrl, String apiVersion, String phoneNumberId, String accessToken,
                           String appSecret, String verifyToken) {}
}
