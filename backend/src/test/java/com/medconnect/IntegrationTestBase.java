package com.medconnect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.medconnect.auth.service.Totp;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

/** Real PostgreSQL, RabbitMQ, Redis and S3 in containers; only Meta (WireMock) and SMTP are faked. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(IntegrationTestBase.FakeMail.class)
public abstract class IntegrationTestBase {
    protected static final String PASSWORD = "Correct-Horse-9";
    protected static final String APP_SECRET = "test-app-secret";
    private static final String SUPER_EMAIL = "root@test.local";
    private static String superAdminToken;

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    @ServiceConnection
    static final RabbitMQContainer RABBIT =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine").asCompatibleSubstituteFor("rabbitmq"));
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    static final GenericContainer<?> S3 = new GenericContainer<>("rustfs/rustfs:1.1.0").withExposedPorts(9000)
            .withEnv("RUSTFS_ACCESS_KEY", "test-access").withEnv("RUSTFS_SECRET_KEY", "test-secret-key")
            .withEnv("RUSTFS_REGION", "ap-south-1");
    protected static final WireMockServer META =
            new WireMockServer(options().dynamicPort().globalTemplating(true));

    static {
        Startables.deepStart(Stream.of(POSTGRES, RABBIT, REDIS, S3)).join();
        META.start();
        META.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathMatching("/v23.0/platform/media")).willReturn(okJson("{\"id\":\"media-1\"}")));
        META.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathMatching("/v23.0/platform/messages")).atPriority(10)
                .willReturn(aResponse().withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.{{randomValue type='UUID'}}\"}]}")));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.mail.host", () -> "unused");
        r.add("management.server.port", () -> "0");
        r.add("app.security.jwt-secret", () -> "dGVzdC1vbmx5LWp3dC1zZWNyZXQtdGVzdC1vbmx5LWp3dC1zZWNyZXQ=");
        r.add("app.security.encryption-key", () -> "ZGV2LW9ubHktMzItYnl0ZS1hZXMta2V5LTAxMjM0NTY=");
        r.add("app.bootstrap-admin.email", () -> SUPER_EMAIL);
        r.add("app.bootstrap-admin.password", () -> PASSWORD);
        r.add("app.storage.bucket", () -> "test");
        r.add("app.storage.endpoint", () -> "http://" + S3.getHost() + ":" + S3.getMappedPort(9000));
        r.add("app.storage.access-key", () -> "test-access");
        r.add("app.storage.secret-key", () -> "test-secret-key");
        r.add("app.storage.create-bucket", () -> "true");
        r.add("app.messaging.provider", () -> "meta");
        r.add("app.messaging.email-from", () -> "no-reply@test.local");
        r.add("app.messaging.retry-delays", () -> "200ms,200ms,200ms");
        r.add("app.messaging.whatsapp.base-url", META::baseUrl);
        r.add("app.messaging.whatsapp.phone-number-id", () -> "platform");
        r.add("app.messaging.whatsapp.access-token", () -> "token");
        r.add("app.messaging.whatsapp.app-secret", () -> APP_SECRET);
        r.add("app.messaging.whatsapp.verify-token", () -> "verify-me");
    }

    @TestConfiguration
    static class FakeMail {
        @Bean
        @Primary
        CapturingMailSender capturingMailSender() {
            return new CapturingMailSender();
        }
    }

    public static class CapturingMailSender extends JavaMailSenderImpl {
        public final List<MimeMessage> sent = new CopyOnWriteArrayList<>();

        @Override
        public void send(MimeMessage message) {
            sent.add(message);
        }
    }

    public record Reply(int status, JsonNode body, byte[] raw) {
        public JsonNode data() {
            assertThat(status).as("response %s", body).isBetween(200, 299);
            return body.path("data");
        }

        public String errorCode() {
            return body.path("error").path("code").asText();
        }
    }

    /** One onboarded clinic with a doctor and a receptionist. */
    public record TestClinic(UUID id, String adminEmail, String doctorEmail, String admin, String doctor,
                             String reception) {}

    @LocalServerPort
    int port;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected ObjectMapper mapper;
    @Autowired
    protected CapturingMailSender mail;
    protected RestClient http;

    @BeforeEach
    void createClient() {
        http = RestClient.builder().requestFactory(new JdkClientHttpRequestFactory())
                .baseUrl("http://localhost:" + port).build();
    }

    protected Reply call(HttpMethod method, String path, String token, Object body) {
        var spec = http.method(method).uri(java.net.URI.create("http://localhost:" + port + path));
        if (token != null) spec.header("Authorization", "Bearer " + token);
        if (body != null) spec.contentType(MediaType.APPLICATION_JSON).body(body);
        return spec.exchange((req, res) -> {
            byte[] raw = res.getBody().readAllBytes();
            var type = res.getHeaders().getContentType();
            boolean json = type != null && type.isCompatibleWith(MediaType.APPLICATION_JSON);
            return new Reply(res.getStatusCode().value(), json ? mapper.readTree(raw) : mapper.nullNode(), raw);
        });
    }

    protected Reply get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    protected Reply post(String path, String token, Object body) {
        return call(HttpMethod.POST, path, token, body);
    }

    protected Reply put(String path, String token, Object body) {
        return call(HttpMethod.PUT, path, token, body);
    }

    protected Reply patch(String path, String token, Object body) {
        return call(HttpMethod.PATCH, path, token, body);
    }

    protected Reply login(String email, String password) {
        var role = jdbc.queryForList("SELECT role FROM app_user WHERE email = ?", String.class, email);
        return loginAs(role.isEmpty() ? "doctor" : role.getFirst().toLowerCase().replace('_', '-'), email, password);
    }

    protected Reply loginAs(String role, String email, String password) {
        return post("/api/v1/auth/login/" + role, null, Map.of("email", email, "password", password));
    }

    protected String tokenFor(String email) {
        JsonNode reply = login(email, PASSWORD).data();
        return reply.has("challenge")
                ? setUpTwoStep(reply).path("session").path("accessToken").asText() : reply.path("accessToken").asText();
    }

    /** First sign-in of an admin; answers the reply to the login. */
    protected JsonNode setUpTwoStep(JsonNode login) {
        return verify(login, code(login.path("setup").path("secret").asText(), 0)).data();
    }

    protected Reply verify(JsonNode login, String code) {
        return post("/api/v1/auth/login/verify", null, Map.of("challenge", login.path("challenge").asText(), "code", code));
    }

    /** Each code works once, so a second sign-in within 30 seconds uses the next one. */
    protected static String code(String secret, int stepsAhead) {
        return Totp.code(secret, Totp.step(java.time.Instant.now()) + stepsAhead);
    }

    /** Signed in once: the test classes run in parallel, and many simultaneous logins to one account are refused. */
    protected String superAdmin() {
        synchronized (SUPER_EMAIL) {
            if (superAdminToken == null) superAdminToken = tokenFor(SUPER_EMAIL);
            return superAdminToken;
        }
    }

    protected TestClinic newClinic() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "admin-" + tag + "@test.local";
        String doctorEmail = "doctor-" + tag + "@test.local";
        String receptionEmail = "desk-" + tag + "@test.local";
        JsonNode clinic = post("/api/v1/admin/clinics", superAdmin(), Map.of(
                "clinic", Map.of("name", "Clinic " + tag, "type", "CLINIC", "city", "Pune", "phone", "9800000000"),
                "admin", Map.of("fullName", "Admin", "email", adminEmail, "password", PASSWORD))).data();
        String admin = tokenFor(adminEmail);
        post("/api/v1/clinic/users", admin, Map.of("fullName", "Dr. Asha Mehta", "email", doctorEmail,
                "phone", "9811111111", "password", PASSWORD, "role", "DOCTOR", "doctor",
                Map.of("registrationNo", "MH-12345", "qualification", "MBBS, MD", "consultationFee", 500))).data();
        post("/api/v1/clinic/users", admin, Map.of("fullName", "Desk", "email", receptionEmail,
                "password", PASSWORD, "role", "RECEPTIONIST")).data();
        // no quiet hours, so results do not depend on when the tests run
        put("/api/v1/clinic/settings", admin, settings(Map.of())).data();
        return new TestClinic(UUID.fromString(clinic.path("id").asText()), adminEmail, doctorEmail, admin,
                tokenFor(doctorEmail), tokenFor(receptionEmail));
    }

    protected static Map<String, Object> settings(Map<String, Object> changes) {
        var all = new java.util.HashMap<String, Object>(Map.of("reminderDaysBefore", 2, "reminderSendHour", 10,
                "quietHoursStart", 0, "quietHoursEnd", 0, "skipPastReminders", false, "messagesEnabled", true,
                "patientChannel", "WHATSAPP",
                "smsFallbackEnabled", false, "includeDiagnosis", false, "defaultLanguage", "en"));
        all.putAll(changes);
        return all;
    }

    protected static String newPhone() {
        return "+919" + ThreadLocalRandom.current().nextLong(100_000_000L, 1_000_000_000L);
    }

    protected static Map<String, Object> patient(String phone, String name, boolean consent) {
        return Map.of("phone", phone, "fullName", name, "gender", "MALE", "dateOfBirth", "1988-04-12",
                "messageConsent", consent);
    }

    protected static Map<String, Object> medicine(String name, int days) {
        return Map.of("medicineName", name, "dosage", "1 tablet", "frequency", "1-0-1", "timing", "AFTER_FOOD",
                "durationDays", days);
    }

    protected static Map<String, Object> visit(Map<String, Object> patient, List<Map<String, Object>> items) {
        return Map.of("patient", patient, "visitType", "NEW", "chiefComplaint", "Fever for 3 days",
                "clinicalNotes", "secret clinical note",
                "vitals", Map.of("bp", "128/84", "pulse", 92, "tempF", 101.2),
                "diagnoses", List.of(Map.of("freeText", "Suspected dengue", "primary", true)),
                "advice", "Fluids <b>& rest</b>", "prescription", Map.of("items", items));
    }
}
