package com.medconnect.notification.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medconnect.common.config.AppProperties;
import com.medconnect.common.security.RateLimiter;
import com.medconnect.common.storage.StorageService;
import com.medconnect.notification.Channel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Meta WhatsApp Cloud API. PDFs are uploaded as media, so the storage bucket never has to be reachable by Meta. */
@Component
@ConditionalOnProperty(name = "app.messaging.provider", havingValue = "meta")
public class WhatsAppCloudSender implements MessageChannelSender {
    /** Throttling codes that Meta returns with HTTP 400. */
    private static final Set<Integer> THROTTLED = Set.of(4, 80007, 130429, 131048, 131056);

    private final AppProperties.WhatsApp config;
    private final int maxPerSecond;
    private final StorageService storage;
    private final RateLimiter rateLimiter;
    private final ObjectMapper mapper;
    private final RestClient http;

    public WhatsAppCloudSender(AppProperties props, StorageService storage, RateLimiter rateLimiter,
                               ObjectMapper mapper) {
        this.config = props.messaging().whatsapp();
        if (!StringUtils.hasText(config.accessToken()) || !StringUtils.hasText(config.phoneNumberId())
                || !StringUtils.hasText(config.appSecret()) || !StringUtils.hasText(config.verifyToken())) {
            throw new IllegalStateException("app.messaging.whatsapp needs phone-number-id, access-token, "
                    + "app-secret and verify-token when the provider is meta");
        }
        this.maxPerSecond = props.messaging().maxMessagesPerSecond();
        this.storage = storage;
        this.rateLimiter = rateLimiter;
        this.mapper = mapper;
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build());
        requests.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(requests)
                .baseUrl(config.baseUrl() + "/" + config.apiVersion())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + config.accessToken()).build();
    }

    @Override
    public Channel channel() {
        return Channel.WHATSAPP;
    }

    @Override
    public SendResult send(OutboundMessage m) {
        String from = StringUtils.hasText(m.senderPhoneNumberId()) ? m.senderPhoneNumberId() : config.phoneNumberId();
        try {
            waitForSlot(from);
            List<Map<String, Object>> components = new ArrayList<>();
            if (m.documentKey() != null) {
                components.add(Map.of("type", "header", "parameters", List.of(Map.of("type", "document",
                        "document", Map.of("id", upload(from, m), "filename", m.documentFileName())))));
            }
            components.add(Map.of("type", "body", "parameters", m.params().stream()
                    .map(p -> Map.of("type", "text", "text", templateSafe(p))).toList()));
            JsonNode response = http.post().uri("/{from}/messages", from).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("messaging_product", "whatsapp", "to", m.to().substring(1), "type", "template",
                            "template", Map.of("name", m.providerTemplate(),
                                    "language", Map.of("code", m.language()), "components", components)))
                    .retrieve().body(JsonNode.class);
            String wamid = response == null ? "" : response.path("messages").path(0).path("id").asText();
            return wamid.isEmpty() ? SendResult.retry("NO_MESSAGE_ID", "Provider returned no message id")
                    : SendResult.ok(wamid);
        } catch (RestClientResponseException e) {
            return classify(e);
        } catch (ResourceAccessException e) {
            return SendResult.retry("NETWORK_ERROR", "Provider could not be reached");
        }
    }

    private String upload(String from, OutboundMessage m) {
        var body = new MultipartBodyBuilder();
        body.part("messaging_product", "whatsapp");
        body.part("type", MediaType.APPLICATION_PDF_VALUE);
        body.part("file", new ByteArrayResource(storage.get(m.documentKey())) {
            @Override
            public String getFilename() {
                return m.documentFileName();
            }
        }, MediaType.APPLICATION_PDF);
        JsonNode response = http.post().uri("/{from}/media", from).contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body.build()).retrieve().body(JsonNode.class);
        String id = response == null ? "" : response.path("id").asText();
        if (id.isEmpty()) throw new IllegalStateException("Media upload returned no id");
        return id;
    }

    private SendResult classify(RestClientResponseException e) {
        int code = 0;
        String message = "HTTP " + e.getStatusCode().value();
        try {
            JsonNode error = mapper.readTree(e.getResponseBodyAsByteArray()).path("error");
            code = error.path("code").asInt();
            if (error.hasNonNull("message")) message = error.path("message").asText();
        } catch (java.io.IOException ignored) {
            // not JSON; the status code has to do
        }
        int status = e.getStatusCode().value();
        // 401: the token expired, which an operator can fix while the message waits
        boolean retryable = status >= 500 || status == 429 || status == 401 || THROTTLED.contains(code);
        String errorCode = code != 0 ? String.valueOf(code) : "HTTP_" + status;
        return retryable ? SendResult.retry(errorCode, message) : SendResult.reject(errorCode, message);
    }

    /** Shared by all instances, so together they stay below the number's throughput limit. */
    private void waitForSlot(String from) {
        while (rateLimiter.hit("whatsapp:" + from + ":" + Instant.now().getEpochSecond(), Duration.ofSeconds(5))
                > maxPerSecond) {
            try {
                Thread.sleep(1000 - System.currentTimeMillis() % 1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting to send", e);
            }
        }
    }

    /** Meta rejects parameters that are empty or contain line breaks, tabs or long runs of spaces. */
    private static String templateSafe(String value) {
        String clean = value.replaceAll("\\s+", " ").trim();
        return clean.isEmpty() ? "-" : clean;
    }
}
