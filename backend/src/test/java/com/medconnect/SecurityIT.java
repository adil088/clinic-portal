package com.medconnect;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.boot.test.web.server.LocalServerPort;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class SecurityIT extends IntegrationTestBase {
    @LocalServerPort
    int serverPort;

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + serverPort + path));
    }

    private int send(HttpRequest request) throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(request, BodyHandlers.ofString()).statusCode();
        }
    }

    @Test
    void hugeBodiesAreRefusedWithOrWithoutAnnouncedSize() throws Exception {
        byte[] body = new byte[2 * 1024 * 1024 + 1];
        var chunked = request("/webhooks/whatsapp").header(HttpHeaders.CONTENT_TYPE, "application/json")
                .POST(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body))).build();
        assertThat(send(chunked)).isEqualTo(413);
        // the answer comes before any of the body is sent
        try (var socket = new Socket("localhost", serverPort)) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(("POST /webhooks/whatsapp HTTP/1.1\r\nHost: localhost\r\n"
                    + "Content-Type: application/json\r\nContent-Length: 100000000\r\n\r\n").getBytes());
            assertThat(new BufferedReader(new InputStreamReader(socket.getInputStream())).readLine()).contains("413");
        }
    }

    @Test
    void guessesSentAtOnceAreStillLimited() throws Exception {
        String email = newClinic().adminEmail();
        try (var pool = Executors.newFixedThreadPool(30)) {
            List<Callable<Integer>> guesses = IntStream.range(0, 30)
                    .<Callable<Integer>>mapToObj(i -> () -> login(email, "guess" + i).status()).toList();
            int checked = 0;
            for (var guess : pool.invokeAll(guesses)) if (guess.get() == 401) checked++;
            assertThat(checked).isEqualTo(5);
        }
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log a JOIN app_user u ON u.id = a.user_id
                WHERE u.email = ? AND a.action = 'LOGIN_FAILED'""", Integer.class, email)).isEqualTo(5));
    }

    @Test
    void correctLoginsDoNotUseUpTheLimit() {
        String email = newClinic().adminEmail();
        for (int i = 0; i < 55; i++) assertThat(login(email, PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void currentPasswordCannotBeGuessedWithoutLimit() {
        String token = newClinic().reception();
        var guess = Map.of("currentPassword", "wrong", "newPassword", "Another-Horse-9");
        for (int i = 0; i < 5; i++) assertThat(post("/api/v1/auth/change-password", token, guess).status()).isEqualTo(400);
        assertThat(post("/api/v1/auth/change-password", token, guess).status()).isEqualTo(429);
    }

    @Test
    void hugePageNumbersAreABadRequest() {
        String token = newClinic().reception();
        assertThat(get("/api/v1/patients/search?name=a&page=99999999&size=100", token).status()).isEqualTo(400);
    }

    @Test
    void theListOfAllPatientsStaysInsideTheClinic() {
        TestClinic clinic = newClinic();
        TestClinic other = newClinic();
        for (String name : List.of("Zoya", "Anil")) post("/api/v1/patients", clinic.reception(), patient(newPhone(), name, false)).data();
        post("/api/v1/patients", other.reception(), patient(newPhone(), "Stranger", false)).data();
        for (String token : List.of(clinic.doctor(), clinic.reception())) {
            var page = get("/api/v1/patients/search", token).data();
            assertThat(page.path("totalElements").asInt()).isEqualTo(2);
            assertThat(page.path("items").findValuesAsText("fullName")).containsExactly("Anil", "Zoya");
        }
        assertThat(get("/api/v1/patients/search", clinic.admin()).status()).isEqualTo(403);
        assertThat(get("/api/v1/patients/search", superAdmin()).status()).isEqualTo(403);
        assertThat(get("/api/v1/patients/search", null).status()).isEqualTo(401);
    }

    @Test
    void signaturesMustBeSmallRealImages() throws Exception {
        TestClinic clinic = newClinic();
        assertThat(upload(clinic, png(400, 150))).isEqualTo(200);
        assertThat(upload(clinic, png(2001, 10))).as("too large once unpacked").isEqualTo(400);
        assertThat(upload(clinic, new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0})).as("damaged").isEqualTo(400);
        byte[] whole = png(400, 150);
        assertThat(upload(clinic, Arrays.copyOf(whole, whole.length / 2))).as("cut off").isEqualTo(400);
        assertThat(upload(clinic, "<svg/>".getBytes())).isEqualTo(400);
    }

    @Test
    void textWithAZeroCharacterIsRefused() {
        TestClinic clinic = newClinic();
        var visit = new java.util.HashMap<>(visit(patient(newPhone(), "Xaver", true), List.of(medicine("Dolo", 3))));
        visit.put("clinicalNotes", "a\u0000b");
        assertThat(post("/api/v1/visits", clinic.doctor(), visit).status()).isEqualTo(400);
    }

    private int upload(TestClinic clinic, byte[] image) throws Exception {
        var body = new ByteArrayOutputStream();
        body.write("--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"s.png\"\r\n\r\n".getBytes());
        body.write(image);
        body.write("\r\n--x--\r\n".getBytes());
        return send(request("/api/v1/doctors/me/signature").header("Authorization", "Bearer " + clinic.doctor())
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=x")
                .PUT(BodyPublishers.ofByteArray(body.toByteArray())).build());
    }

    private static byte[] png(int width, int height) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY), "png", out);
        return out.toByteArray();
    }

    @Test
    void validRequestsOfTheWrongRoleAreRefused() {
        TestClinic c = newClinic();
        String any = "/" + java.util.UUID.randomUUID();
        var user = Map.of("fullName", "Xaver", "email", "x-" + c.id() + "@test.local", "password", PASSWORD, "role", "RECEPTIONIST");
        var clinic = Map.of("name", "X", "type", "CLINIC");
        var patient = Map.of("phone", newPhone(), "fullName", "Xaver");
        var details = Map.of("registrationNo", "1");
        var visit = visit(patient(newPhone(), "Xaver", true), List.of(medicine("Dolo", 3)));
        for (String token : List.of(c.admin(), c.doctor(), c.reception())) {
            assertThat(post("/api/v1/admin/clinics", token, Map.of("clinic", clinic, "admin", user)).status()).isEqualTo(403);
            assertThat(patch("/api/v1/admin/clinics" + any + "/status", token, Map.of("status", "SUSPENDED")).status()).isEqualTo(403);
        }
        for (String token : List.of(superAdmin(), c.doctor(), c.reception())) {
            assertThat(put("/api/v1/clinic", token, clinic).status()).isEqualTo(403);
            assertThat(put("/api/v1/clinic/settings", token, settings(Map.of())).status()).isEqualTo(403);
            assertThat(post("/api/v1/clinic/users", token, user).status()).isEqualTo(403);
            assertThat(patch("/api/v1/clinic/users" + any + "/status", token, Map.of("status", "DISABLED")).status()).isEqualTo(403);
        }
        for (String token : List.of(superAdmin(), c.admin(), c.reception())) {
            assertThat(post("/api/v1/visits", token, visit).status()).isEqualTo(403);
            assertThat(put("/api/v1/visits" + any, token, Map.of("visitType", "NEW")).status()).isEqualTo(403);
            assertThat(put("/api/v1/doctors/me", token, details).status()).isEqualTo(403);
            assertThat(post("/api/v1/medicines", token, Map.of("brandName", "X")).status()).isEqualTo(403);
            assertThat(patch("/api/v1/reminders" + any, token, Map.of("action", "CANCEL")).status()).isEqualTo(403);
        }
        for (String token : List.of(superAdmin(), c.admin())) {
            assertThat(put("/api/v1/patients" + any, token, patient).status()).isEqualTo(403);
            assertThat(post("/api/v1/patients" + any + "/consents", token,
                    Map.of("channel", "WHATSAPP", "granted", true)).status()).isEqualTo(403);
        }
    }

    @Test
    void everyFieldRefusesWhatDoesNotBelongThere() {
        TestClinic clinic = newClinic();
        var patient = new java.util.HashMap<String, Object>(patient(newPhone(), "Ravi Kumar", false));
        record Bad(String field, Object value) {}
        for (Bad bad : List.of(new Bad("phone", "98765432101"), new Bad("phone", "5876543210"), new Bad("phone", "+447700900123"),
                new Bad("fullName", "Ravi 2"), new Bad("fullName", "रवि"), new Bad("fullName", "R"), new Bad("dateOfBirth", "1850-01-01"),
                new Bad("dateOfBirth", "2999-01-01"), new Bad("bloodGroup", "C+"))) {
            refused("/api/v1/patients", clinic.reception(), patient, bad.field(), bad.value());
        }
        var details = new java.util.HashMap<String, Object>(Map.of("name", "City Clinic", "type", "CLINIC"));
        for (Bad bad : List.of(new Bad("pincode", "22900"), new Bad("pincode", "2290011"), new Bad("pincode", "012345"),
                new Bad("phone", "25531234"), new Bad("phone", "020255312345"), new Bad("city", "Pune 4"), new Bad("state", "महाराष्ट्र"),
                new Bad("email", "clinic@local"), new Bad("registrationNo", "none"), new Bad("name", "सिटी"), new Bad("addressLine", "पुणे"))) {
            assertThat(put("/api/v1/clinic", clinic.admin(), with(details, bad.field(), bad.value())).errorCode())
                    .as("%s", bad).isEqualTo("VALIDATION_FAILED");
        }
        details.putAll(Map.of("pincode", "411001", "phone", "(020) 2553-1234", "city", "Pune", "state", "Maharashtra",
                "email", "city@clinic.in", "registrationNo", "MH/2020-1", "addressLine", "12, M.G. Road"));
        assertThat(put("/api/v1/clinic", clinic.admin(), details).status()).isEqualTo(200);

        var doctor = new java.util.HashMap<String, Object>(Map.of("registrationNo", "MH-1"));
        for (Bad bad : List.of(new Bad("registrationNo", "MH#1"), new Bad("consultationFee", -1), new Bad("consultationFee", 100001),
                new Bad("consultationFee", 10.555), new Bad("qualification", "एमबीबीएस"))) {
            assertThat(put("/api/v1/doctors/me", clinic.doctor(), with(doctor, bad.field(), bad.value())).errorCode())
                    .as("%s", bad).isEqualTo("VALIDATION_FAILED");
        }

        var visit = new java.util.HashMap<String, Object>(Map.of("patient", patient, "visitType", "NEW", "chiefComplaint", "Fever"));
        for (Object vitals : List.of(Map.of("bp", "80/120"), Map.of("bp", "120"), Map.of("pulse", 500), Map.of("tempF", 37),
                Map.of("weightKg", 0), Map.of("spo2", 101))) {
            refused("/api/v1/visits", clinic.doctor(), visit, "vitals", vitals);
        }
        refused("/api/v1/visits", clinic.doctor(), visit, "chiefComplaint", "बुखार");
        assertThat(post("/api/v1/visits", clinic.doctor(), with(visit, "followUpDate", "2062-01-01")).status()).isEqualTo(400);
        visit.put("vitals", Map.of("bp", "120/80", "pulse", 72, "tempF", 98.6, "weightKg", 3.125, "spo2", 98));
        assertThat(post("/api/v1/visits", clinic.doctor(), visit).status()).isEqualTo(201);
    }

    private void refused(String path, String token, Map<String, Object> valid, String field, Object value) {
        assertThat(post(path, token, with(valid, field, value)).errorCode()).as("%s = %s", field, value).isEqualTo("VALIDATION_FAILED");
    }

    private static Map<String, Object> with(Map<String, Object> valid, String field, Object value) {
        var copy = new java.util.HashMap<>(valid);
        copy.put(field, value);
        return copy;
    }
}
