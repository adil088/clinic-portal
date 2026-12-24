package com.medconnect;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class TwoStepIT extends IntegrationTestBase {
    private static final String OWN_RESET = "/api/v1/auth/two-step/reset";

    private String email;
    private String clinicId;

    /** A clinic whose admin has never signed in. */
    @BeforeEach
    void onboard() {
        email = "new-" + UUID.randomUUID() + "@test.local";
        clinicId = post("/api/v1/admin/clinics", superAdmin(), Map.of("clinic", Map.of("name", "C", "type", "CLINIC"),
                "admin", Map.of("fullName", "Admin", "email", email, "password", PASSWORD))).data().path("id").asText();
    }

    private JsonNode passwordStep() {
        return login(email, PASSWORD).data();
    }

    @Test
    void anAdminSetsUpTheAppAndNeedsACodeFromThenOn() {
        JsonNode first = passwordStep();
        String secret = first.path("setup").path("secret").asText();
        assertThat(first.has("accessToken")).as("the password alone gives no session").isFalse();
        assertThat(first.path("setup").path("appLink").asText())
                .startsWith("otpauth://totp/Clinic%20Portal").contains("secret=" + secret).contains("issuer=Clinic%20Portal");
        assertThat(get("/api/v1/clinic", first.path("challenge").asText()).status()).isEqualTo(401);
        assertThat(verify(first, code(secret, 5)).status()).isEqualTo(400);

        JsonNode done = setUpTwoStep(first);
        String token = done.path("session").path("accessToken").asText();
        assertThat(get("/api/v1/clinic", token).status()).isEqualTo(200);
        assertThat(done.path("recoveryCodes")).hasSize(10);
        assertThat(verify(first, code(secret, 1)).status()).as("a challenge works once").isEqualTo(401);

        JsonNode second = passwordStep();
        assertThat(second.path("setup").isNull()).as("the secret is never shown again").isTrue();
        assertThat(verify(second, code(secret, 0)).status()).as("a code works once").isEqualTo(400);
        JsonNode again = verify(second, code(secret, 1)).data();
        assertThat(again.path("recoveryCodes")).isEmpty();

        String stored = jdbc.queryForObject("SELECT totp_secret FROM app_user WHERE email = ?", String.class, email);
        assertThat(stored).startsWith("v1:").doesNotContain(secret);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(mail.sent).anySatisfy(m -> {
            assertThat(m.getAllRecipients()[0]).hasToString(email);
            assertThat(m.getSubject()).isEqualTo("Two-step sign-in is on");
        }));
    }

    @Test
    void recoveryCodesWorkOnceEvenInParallel() throws Exception {
        JsonNode codes = setUpTwoStep(passwordStep()).path("recoveryCodes");
        String typed = codes.get(0).asText().toLowerCase().replaceAll("(.{4})(?=.)", "$1-");
        assertThat(verify(passwordStep(), typed).status()).isEqualTo(200);
        assertThat(verify(passwordStep(), typed).status()).isEqualTo(400);

        JsonNode a = passwordStep();
        JsonNode b = passwordStep();
        try (var pool = Executors.newFixedThreadPool(2)) {
            String code = codes.get(1).asText();
            var results = pool.invokeAll(List.<Callable<Integer>>of(() -> verify(a, code).status(), () -> verify(b, code).status()));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 400);
        }
        JsonNode session = verify(passwordStep(), codes.get(2).asText()).data().path("session");
        assertThat(get("/api/v1/auth/two-step", session.path("accessToken").asText()).data().path("recoveryCodesLeft").asInt())
                .isEqualTo(7);
    }

    @Test
    void guessingIsLimitedAcrossSignIns() {
        JsonNode first = passwordStep();
        String secret = first.path("setup").path("secret").asText();
        setUpTwoStep(first);
        for (int i = 0; i < 5; i++) assertThat(verify(passwordStep(), "wrong").status()).isEqualTo(400);
        assertThat(verify(passwordStep(), code(secret, 1)).status()).as("a new sign-in buys no more guesses").isEqualTo(429);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log a JOIN app_user u ON u.id = a.user_id
                WHERE u.email = ? AND a.action = 'LOGIN_FAILED' AND a.entity_type = 'TWO_STEP'""", Integer.class, email)).isEqualTo(5));
    }

    @Test
    void aSignInThatIsHalfDoneEndsWhenThePasswordOrTheSetupChanges() {
        JsonNode stale = passwordStep();
        String staleSecret = stale.path("setup").path("secret").asText();
        String token = setUpTwoStep(passwordStep()).path("session").path("accessToken").asText();
        assertThat(verify(stale, code(staleSecret, 0)).status()).as("cannot replace the app that was set up").isEqualTo(401);

        JsonNode waiting = passwordStep();
        post("/api/v1/auth/change-password", token, Map.of("currentPassword", PASSWORD, "newPassword", "Another-Horse-9")).data();
        assertThat(verify(waiting, "123456").status()).isEqualTo(401);
    }

    @Test
    void settingUpAgainNeedsACodeAndEndsTheOldSetup() {
        JsonNode first = passwordStep();
        String secret = first.path("setup").path("secret").asText();
        JsonNode done = setUpTwoStep(first);
        String token = done.path("session").path("accessToken").asText();
        String recovery = done.path("recoveryCodes").get(0).asText();
        assertThat(post(OWN_RESET, token, Map.of("code", "wrong")).status()).isEqualTo(400);
        assertThat(post(OWN_RESET, token, Map.of("code", code(secret, 1))).status()).isEqualTo(200);
        assertThat(post("/api/v1/auth/refresh", null, Map.of("refreshToken", done.path("session").path("refreshToken").asText()))
                .status()).isEqualTo(401);
        JsonNode next = passwordStep();
        assertThat(next.path("setup").path("secret").asText()).isNotEmpty().isNotEqualTo(secret);
        assertThat(verify(next, recovery).status()).as("old recovery codes are gone").isEqualTo(400);
        assertThat(setUpTwoStep(next).path("recoveryCodes")).hasSize(10);
    }

    @Test
    void onlyASuperAdminResetsAClinicAdminAndOnlyInTheNamedClinic() {
        setUpTwoStep(passwordStep());
        TestClinic other = newClinic();
        var body = Map.of("email", email);
        String path = "/api/v1/admin/clinics/" + clinicId + "/two-step/reset";
        assertThat(post(path, other.admin(), body).status()).isEqualTo(403);
        assertThat(post("/api/v1/admin/clinics/" + other.id() + "/two-step/reset", superAdmin(), body).status()).isEqualTo(404);
        assertThat(post(path, superAdmin(), Map.of("email", other.adminEmail())).status()).isEqualTo(404);
        assertThat(passwordStep().path("setup").isNull()).isTrue();
        assertThat(post(path, superAdmin(), body).status()).isEqualTo(200);
        assertThat(passwordStep().path("setup").isNull()).isFalse();
    }

    @Test
    void doctorsAndReceptionistsSignInAsBefore() {
        TestClinic clinic = newClinic();
        assertThat(login(clinic.doctorEmail(), PASSWORD).data().has("accessToken")).isTrue();
        assertThat(get("/api/v1/auth/two-step", clinic.doctor()).status()).isEqualTo(403);
        assertThat(post(OWN_RESET, clinic.reception(), Map.of("code", "123456")).status()).isEqualTo(403);
    }
}
