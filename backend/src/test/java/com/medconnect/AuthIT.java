package com.medconnect;

import com.fasterxml.jackson.databind.JsonNode;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class AuthIT extends IntegrationTestBase {

    private Reply refresh(String token) {
        return post("/api/v1/auth/refresh", null, Map.of("refreshToken", token));
    }

    @Test
    void refreshTokensRotateAndReuseEndsTheSession() {
        TestClinic clinic = newClinic();
        String first = login(clinic.doctorEmail(), PASSWORD).data().path("refreshToken").asText();
        JsonNode rotated = refresh(first).data();
        assertThat(get("/api/v1/doctors/me", rotated.path("accessToken").asText()).status()).isEqualTo(200);
        jdbc.update("UPDATE refresh_token SET revoked_at = revoked_at - interval '31 seconds' WHERE user_id = "
                + "(SELECT id FROM app_user WHERE email = ?)", clinic.doctorEmail());
        assertThat(refresh(first).status()).as("a used token").isEqualTo(401);
        assertThat(refresh(rotated.path("refreshToken").asText()).status()).as("its whole family").isEqualTo(401);
    }

    @Test
    void aLostAnswerDoesNotEndTheSessionButSigningOutDoes() {
        TestClinic clinic = newClinic();
        String first = login(clinic.doctorEmail(), PASSWORD).data().path("refreshToken").asText();
        assertThat(refresh(first).status()).as("the answer that gets lost").isEqualTo(200);
        String second = refresh(first).data().path("refreshToken").asText();
        String third = refresh(second).data().path("refreshToken").asText();
        post("/api/v1/auth/logout", null, Map.of("refreshToken", third));
        for (String token : java.util.List.of(first, second, third)) assertThat(refresh(token).status()).isEqualTo(401);
    }

    @Test
    void aLoginThatIsNotRenewedEndsAfter30Minutes() {
        TestClinic clinic = newClinic();
        String token = login(clinic.doctorEmail(), PASSWORD).data().path("refreshToken").asText();
        String ofDoctor = " WHERE user_id = (SELECT id FROM app_user WHERE email = ?)";
        assertThat(jdbc.queryForObject("SELECT bool_and(expires_at BETWEEN now() + interval '29 minutes' AND now() + interval '30 minutes') "
                + "FROM refresh_token" + ofDoctor, Boolean.class, clinic.doctorEmail())).isTrue();
        jdbc.update("UPDATE refresh_token SET expires_at = expires_at - interval '30 minutes'" + ofDoctor, clinic.doctorEmail());
        assertThat(refresh(token).status()).isEqualTo(401);
        String fresh = login(clinic.doctorEmail(), PASSWORD).data().path("refreshToken").asText();
        assertThat(refresh(fresh).status()).as("signing in again").isEqualTo(200);
    }

    @Test
    void rolesAndMissingTokens() {
        TestClinic clinic = newClinic();
        assertThat(get("/api/v1/clinic/settings", null).status()).isEqualTo(401);
        assertThat(get("/api/v1/clinic/settings", null).errorCode()).isEqualTo("UNAUTHORIZED");
        assertThat(get("/api/v1/clinic/settings", clinic.doctor() + "x").status()).isEqualTo(401);
        assertThat(get("/api/v1/clinic/settings", clinic.doctor()).status()).isEqualTo(403);
        assertThat(get("/api/v1/admin/clinics", clinic.admin()).status()).isEqualTo(403);
        assertThat(get("/api/v1/notifications", superAdmin()).status()).isEqualTo(403);
        assertThat(post("/api/v1/clinic/users", clinic.admin(), Map.of("fullName", "X", "email", "x@test.local",
                "password", PASSWORD, "role", "SUPER_ADMIN")).status()).isEqualTo(400);
        assertThat(get("/api/v1/nothing-here", clinic.admin()).status()).isEqualTo(404);
    }

    @Test
    void repeatedWrongPasswordsAreBlocked() {
        TestClinic clinic = newClinic();
        for (int i = 0; i < 5; i++) assertThat(login(clinic.adminEmail(), "wrong").status()).isEqualTo(401);
        assertThat(login(clinic.adminEmail(), PASSWORD).errorCode()).isEqualTo("TOO_MANY_REQUESTS");
        assertThat(login(clinic.doctorEmail(), PASSWORD).status()).as("other users are not affected").isEqualTo(200);
    }

    @Test
    void eachRoleHasItsOwnSignIn() {
        TestClinic clinic = newClinic();
        String reception = clinic.doctorEmail().replace("doctor-", "desk-");
        var accounts = Map.of("super-admin", "root@test.local", "clinic-admin", clinic.adminEmail(),
                "doctor", clinic.doctorEmail(), "receptionist", reception);
        accounts.forEach((own, email) -> accounts.keySet().forEach(role -> {
            Reply reply = loginAs(role, email, PASSWORD);
            assertThat(reply.status()).as("%s at the sign-in for %s", email, role).isEqualTo(role.equals(own) ? 200 : 403);
            if (!role.equals(own)) {
                assertThat(reply.body().path("data").isNull()).as("no token and no challenge").isTrue();
                assertThat(reply.body().path("error").path("message").asText()).endsWith(own.replace('-', ' '));
            }
        }));
        Reply wrong = loginAs("receptionist", clinic.doctorEmail(), "wrong");
        assertThat(wrong.status()).as("the role stays hidden without the password").isEqualTo(401);
        assertThat(wrong.body().path("error")).isEqualTo(loginAs("doctor", "nobody@test.local", "wrong").body().path("error"));
        assertThat(post("/api/v1/auth/login", null, Map.of("email", clinic.doctorEmail(), "password", PASSWORD)).status())
                .as("the common sign-in is gone").isEqualTo(401);
    }

    @Test
    void wrongPasswordsCountTogetherForAllSignIns() {
        TestClinic clinic = newClinic();
        for (String role : java.util.List.of("super-admin", "clinic-admin", "doctor", "receptionist", "doctor")) {
            assertThat(loginAs(role, clinic.doctorEmail(), "wrong").status()).isEqualTo(401);
        }
        assertThat(loginAs("doctor", clinic.doctorEmail(), PASSWORD).errorCode()).isEqualTo("TOO_MANY_REQUESTS");
    }

    @Test
    void suspendedClinicsAndDisabledUsersCannotSignIn() {
        TestClinic clinic = newClinic();
        String session = login(clinic.doctorEmail(), PASSWORD).data().path("refreshToken").asText();
        String status = "/api/v1/admin/clinics/" + clinic.id() + "/status";
        patch(status, superAdmin(), Map.of("status", "SUSPENDED")).data();
        assertThat(login(clinic.adminEmail(), PASSWORD).status()).isEqualTo(403);
        assertThat(refresh(session).status()).isEqualTo(403);
        patch(status, superAdmin(), Map.of("status", "ACTIVE")).data();
        assertThat(login(clinic.adminEmail(), PASSWORD).status()).isEqualTo(200);

        String doctorId = jdbc.queryForObject("SELECT id::text FROM app_user WHERE email = ?", String.class, clinic.doctorEmail());
        patch("/api/v1/clinic/users/" + doctorId + "/status", clinic.admin(), Map.of("status", "DISABLED")).data();
        assertThat(login(clinic.doctorEmail(), PASSWORD).status()).isEqualTo(403);
    }

    @Test
    void twoAdminsCannotDisableEachOtherAtTheSameMoment() throws Exception {
        TestClinic clinic = newClinic();
        String email = "second-" + clinic.id() + "@test.local";
        String second = post("/api/v1/clinic/users", clinic.admin(), Map.of("fullName", "Second Admin", "email", email,
                "password", PASSWORD, "role", "CLINIC_ADMIN")).data().path("id").asText();
        String first = jdbc.queryForObject("SELECT id::text FROM app_user WHERE email = ?", String.class, clinic.adminEmail());
        String secondToken = tokenFor(email);
        for (int i = 0; i < 5; i++) {
            try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var a = pool.submit(() -> patch("/api/v1/clinic/users/" + second + "/status", clinic.admin(), Map.of("status", "DISABLED")).status());
                var b = pool.submit(() -> patch("/api/v1/clinic/users/" + first + "/status", secondToken, Map.of("status", "DISABLED")).status());
                assertThat(java.util.List.of(a.get(), b.get())).containsExactlyInAnyOrder(200, 403);
            }
            jdbc.update("UPDATE app_user SET status = 'ACTIVE' WHERE clinic_id = ?::uuid", clinic.id());
        }
    }

    @Test
    void passwordResetByEmailCode() {
        TestClinic clinic = newClinic();
        for (int i = 0; i < 5; i++) login(clinic.doctorEmail(), "forgotten");
        assertThat(login(clinic.doctorEmail(), PASSWORD).errorCode()).isEqualTo("TOO_MANY_REQUESTS");
        String forgot = "/api/v1/auth/forgot-password";
        assertThat(post(forgot, null, Map.of("email", "nobody@test.local")).status()).isEqualTo(200);
        assertThat(post(forgot, null, Map.of("email", clinic.doctorEmail())).status()).isEqualTo(200);
        String otp = Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> mail.sent.stream().map(m -> {
            try {
                if (!m.getAllRecipients()[0].toString().equals(clinic.doctorEmail())) return null;
                var code = Pattern.compile("\\d{8}").matcher(m.getContent().toString());
                return code.find() ? code.group() : null;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).filter(java.util.Objects::nonNull).findFirst().orElse(null), java.util.Objects::nonNull);

        String wrong = otp.equals("00000000") ? "11111111" : "00000000";
        String reset = "/api/v1/auth/reset-password";
        assertThat(post(reset, null, Map.of("email", clinic.doctorEmail(), "otp", wrong, "newPassword", "Another-Pass-1"))
                .status()).isEqualTo(400);
        assertThat(post(reset, null, Map.of("email", clinic.doctorEmail(), "otp", otp, "newPassword", "Another-Pass-1"))
                .status()).isEqualTo(200);
        assertThat(login(clinic.doctorEmail(), PASSWORD).status()).as("no longer blocked").isEqualTo(401);
        assertThat(login(clinic.doctorEmail(), "Another-Pass-1").status()).isEqualTo(200);
        assertThat(post(reset, null, Map.of("email", clinic.doctorEmail(), "otp", otp, "newPassword", "Another-Pass-2"))
                .status()).as("a code works once").isEqualTo(400);
    }

    @Test
    void invalidInputUsesTheErrorEnvelope() {
        TestClinic clinic = newClinic();
        Reply reply = post("/api/v1/visits", clinic.doctor(), Map.of("visitType", "NEW"));
        assertThat(reply.status()).isEqualTo(400);
        assertThat(reply.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(reply.body().path("success").asBoolean()).isFalse();
        assertThat(post("/api/v1/patients", clinic.reception(), Map.of("phone", "123", "fullName", "A")).status()).isEqualTo(400);
        assertThat(get("/api/v1/clinic/users?sort=bogus", clinic.admin()).status()).isEqualTo(400);
    }
}
