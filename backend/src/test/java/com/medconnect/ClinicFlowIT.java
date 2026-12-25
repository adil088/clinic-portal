package com.medconnect;

import com.fasterxml.jackson.databind.JsonNode;
import com.medconnect.common.tenant.TenantContext;
import com.medconnect.reminder.ReminderScheduler;
import com.medconnect.report.ReportService;
import com.medconnect.visit.repository.VisitRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

class ClinicFlowIT extends IntegrationTestBase {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    @Autowired
    ReminderScheduler reminderScheduler;
    @Autowired
    ReportService reportService;
    @Autowired
    VisitRepository visitRepository;
    @Autowired
    TransactionTemplate tx;

    private static void eventually(org.awaitility.core.ThrowingRunnable check) {
        Awaitility.await().atMost(Duration.ofSeconds(25)).pollInterval(Duration.ofMillis(200)).untilAsserted(check);
    }

    /** Empty until the workers have created the row, so it can be polled. */
    private Map<String, Object> latest(String sql, String id) {
        return jdbc.queryForList(sql, id).stream().findFirst().orElse(Map.of());
    }

    private Map<String, Object> notification(String referenceId) {
        return latest("SELECT * FROM notification WHERE reference_id = ?::uuid ORDER BY created_at DESC LIMIT 1", referenceId);
    }

    private Map<String, Object> reminder(String visitId) {
        return latest("SELECT * FROM reminder WHERE visit_id = ?::uuid ORDER BY created_at DESC LIMIT 1", visitId);
    }

    private List<com.github.tomakehurst.wiremock.verification.LoggedRequest> messagesTo(String phone) {
        return META.findAll(postRequestedFor(urlPathMatching("/v23.0/platform/messages"))
                .withRequestBody(matchingJsonPath("$.to", equalTo(phone.substring(1)))));
    }

    private int webhook(String json, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(), "HmacSHA256"));
        String signature = "sha256=" + HexFormat.of().formatHex(mac.doFinal(json.getBytes()));
        return http.post().uri("/webhooks/whatsapp").contentType(MediaType.APPLICATION_JSON)
                .header("X-Hub-Signature-256", signature).body(json.getBytes())
                .exchange((req, res) -> res.getStatusCode().value());
    }

    private void patientSends(String phone, String text) throws Exception {
        assertThat(webhook("""
                {"entry":[{"changes":[{"value":{"messages":[{"from":"%s","type":"text","text":{"body":"%s"}}]}}]}]}
                """.formatted(phone.substring(1), text), APP_SECRET)).isEqualTo(200);
    }

    private static String pdfText(String url) {
        try (var pdf = new com.lowagie.text.pdf.PdfReader(URI.create(url).toURL())) {
            return new com.lowagie.text.pdf.parser.PdfTextExtractor(pdf).getTextFromPage(1);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Makes the visit's reminder due and waits until it was sent. */
    private void sendReminderNow(String visitId) {
        eventually(() -> assertThat(reminder(visitId)).containsEntry("status", "PENDING"));
        jdbc.update("UPDATE reminder SET scheduled_at = now() - interval '1 minute' WHERE visit_id = ?::uuid", visitId);
        eventually(() -> {
            reminderScheduler.dispatchDue();
            assertThat(reminder(visitId)).containsEntry("status", "SENT");
        });
    }

    @Test
    void visitIsSavedThenPdfMessageAndReminderFollow() throws Exception {
        TestClinic clinic = newClinic();
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", new ByteArrayResource(Base64.getDecoder().decode(PNG)) {
            @Override
            public String getFilename() {
                return "signature.png";
            }
        });
        int uploaded = http.put().uri("/api/v1/doctors/me/signature").header("Authorization", "Bearer " + clinic.doctor())
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .exchange((req, res) -> res.getStatusCode().value());
        assertThat(uploaded).isEqualTo(200);

        String phone = newPhone();
        JsonNode saved = post("/api/v1/visits", clinic.doctor(), visit(patient(phone, "Ravi Kumar", true),
                List.of(medicine("Paracetamol", 5), medicine("Vitamin D", 20)))).data();
        LocalDate today = LocalDate.now(IST);
        assertThat(saved.path("endDate").asText()).isEqualTo(today.plusDays(19).toString());
        assertThat(OffsetDateTime.parse(saved.path("reminderScheduledFor").asText()))
                .isEqualTo(today.plusDays(17).atTime(10, 0).atZone(IST).toOffsetDateTime());
        assertThat(saved.path("messageStatus").asText()).isEqualTo("QUEUED");
        String visitId = saved.path("visitId").asText();
        String rxId = saved.path("prescriptionId").asText();

        eventually(() -> assertThat(notification(rxId)).containsEntry("status", "SENT"));
        eventually(() -> assertThat(reminder(visitId)).containsEntry("status", "PENDING"));
        assertThat(messagesTo(phone)).hasSize(1);
        JsonNode template = mapper.readTree(messagesTo(phone).getFirst().getBody()).path("template");
        assertThat(template.path("name").asText()).isEqualTo("prescription_shared");
        assertThat(template.at("/components/0/parameters/0/document/id").asText()).isEqualTo("media-1");
        JsonNode params = template.at("/components/1/parameters");
        assertThat(params).hasSize(6);
        assertThat(params.at("/0/text").asText()).isEqualTo("Ravi Kumar");
        assertThat(params.at("/1/text").asText()).isEqualTo("Asha Mehta");
        assertThat(params.at("/4/text").asText()).as("diagnosis is hidden by default").isEqualTo("-");

        String url = get("/api/v1/prescriptions/" + rxId + "/pdf", clinic.doctor()).data().path("url").asText();
        byte[] pdf = http.get().uri(URI.create(url)).retrieve().body(byte[].class);
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        java.nio.file.Files.write(java.nio.file.Path.of("target/sample-prescription.pdf"), pdf);

        JsonNode detail = get("/api/v1/visits/" + visitId, clinic.doctor()).data();
        assertThat(detail.path("clinicalNotes").asText()).isEqualTo("secret clinical note");
        assertThat(detail.at("/vitals/bp").asText()).isEqualTo("128/84");
        assertThat(jdbc.queryForObject("SELECT clinical_notes FROM visit WHERE id = ?::uuid", String.class, visitId))
                .startsWith("v1:").doesNotContain("secret");
        eventually(() -> assertThat(jdbc.queryForList(
                "SELECT action FROM audit_log WHERE entity_type = 'VISIT' AND entity_id = ? AND clinic_id = ?",
                String.class, visitId, clinic.id())).containsExactlyInAnyOrder("CREATE", "VIEW"));

        String wamid = (String) notification(rxId).get("provider_message_id");
        String status = """
                {"entry":[{"changes":[{"value":{"statuses":[{"id":"%s","status":"%s","timestamp":"1767000000"}]}}]}]}""";
        assertThat(webhook(status.formatted(wamid, "read"), APP_SECRET)).isEqualTo(200);
        eventually(() -> assertThat(notification(rxId)).containsEntry("status", "READ"));
        webhook(status.formatted(wamid, "delivered"), APP_SECRET);
        Thread.sleep(500);
        assertThat(notification(rxId)).as("a late status does not move it back").containsEntry("status", "READ");
    }

    @Test
    void clinicsCannotSeeEachOther() {
        TestClinic a = newClinic();
        TestClinic b = newClinic();
        String phone = newPhone();
        JsonNode saved = post("/api/v1/visits", a.doctor(),
                visit(patient(phone, "Meena Shah", true), List.of(medicine("Amoxicillin", 7)))).data();
        String visitId = saved.path("visitId").asText();
        String patientId = saved.path("patientId").asText();
        String rxId = saved.path("prescriptionId").asText();

        for (String path : List.of("/api/v1/visits/" + visitId, "/api/v1/patients/" + patientId,
                "/api/v1/patients/" + patientId + "/visits", "/api/v1/prescriptions/" + rxId + "/pdf")) {
            assertThat(get(path, a.doctor()).status()).as("own %s", path).isEqualTo(200);
            assertThat(get(path, b.doctor()).status()).as("foreign %s", path).isEqualTo(404);
        }
        assertThat(post("/api/v1/prescriptions/" + rxId + "/resend", b.reception(), null).status()).isEqualTo(404);
        eventually(() -> assertThat(reminder(visitId)).containsEntry("status", "PENDING"));
        assertThat(patch("/api/v1/reminders/" + reminder(visitId).get("id"), b.doctor(), Map.of("action", "CANCEL"))
                .status()).isEqualTo(404);
        String search = "/api/v1/patients/search?phone=" + phone.substring(3);
        assertThat(get(search, a.reception()).data().path("totalElements").asInt()).isEqualTo(1);
        assertThat(get(search, b.reception()).data().path("totalElements").asInt()).isZero();

        // the Hibernate filter is a second line of defence, even for a bare findById
        UUID id = UUID.fromString(visitId);
        assertThat(tx.<Boolean>execute(s -> TenantContext.call(a.id(), () -> visitRepository.findById(id).isPresent()))).isTrue();
        assertThat(tx.<Boolean>execute(s -> TenantContext.call(b.id(), () -> visitRepository.findById(id).isPresent()))).isFalse();

        // the same person at clinic B is a separate record: B learns nothing and changes nothing at A
        var withoutBirthDate = Map.of("phone", phone, "fullName", "meena shah");
        JsonNode atB = post("/api/v1/patients", b.reception(), withoutBirthDate).data();
        assertThat(atB.path("id").asText()).isNotEqualTo(patientId);
        assertThat(atB.path("dateOfBirth").isNull()).isTrue();
        put("/api/v1/patients/" + atB.path("id").asText(), b.reception(),
                Map.of("phone", newPhone(), "fullName", "Changed")).data();
        JsonNode atA = get("/api/v1/patients/" + patientId, a.doctor()).data();
        assertThat(atA.path("phone").asText()).isEqualTo(phone);
        assertThat(atA.path("fullName").asText()).isEqualTo("Meena Shah");
    }

    @Test
    void editingReplacesThePrescriptionAndMovesTheReminder() {
        TestClinic clinic = newClinic();
        String phone = newPhone();
        Map<String, Object> request = visit(patient(phone, "Edit Case", true), List.of(medicine("Cefixime", 10)));
        JsonNode first = post("/api/v1/visits", clinic.doctor(), request).data();
        String visitId = first.path("visitId").asText();
        eventually(() -> assertThat(messagesTo(phone)).hasSize(1));

        var edit = new java.util.HashMap<>(request);
        edit.remove("patient");
        edit.put("advice", "Only the advice changed");
        JsonNode same = put("/api/v1/visits/" + visitId, clinic.doctor(), edit).data();
        assertThat(same.path("prescriptionId").asText()).isEqualTo(first.path("prescriptionId").asText());

        edit.put("prescription", Map.of("items", List.of(medicine("Cefixime", 14))));
        JsonNode second = put("/api/v1/visits/" + visitId, clinic.doctor(), edit).data();
        assertThat(second.path("prescriptionId").asText()).isNotEqualTo(first.path("prescriptionId").asText());

        eventually(() -> assertThat(messagesTo(phone)).hasSize(2));
        assertThat(messagesTo(phone)).anySatisfy(m -> assertThat(m.getBodyAsString()).contains("prescription_revised"));
        assertThat(jdbc.queryForObject("SELECT status FROM prescription WHERE id = ?::uuid", String.class,
                first.path("prescriptionId").asText())).isEqualTo("SUPERSEDED");
        eventually(() -> assertThat(jdbc.queryForList(
                "SELECT status || ' ' || due_date FROM reminder WHERE visit_id = ?::uuid", String.class, visitId))
                .containsExactlyInAnyOrder("CANCELLED " + LocalDate.now(IST).plusDays(9),
                        "PENDING " + LocalDate.now(IST).plusDays(13)));

        jdbc.update("UPDATE visit SET created_at = now() - interval '25 hours' WHERE id = ?::uuid", visitId);
        assertThat(put("/api/v1/visits/" + visitId, clinic.doctor(), edit).errorCode()).isEqualTo("EDIT_WINDOW_CLOSED");
    }

    @Test
    void savingAgainAfterALostAnswerChangesTheSameVisit() {
        TestClinic clinic = newClinic();
        String phone = newPhone();
        var request = new java.util.HashMap<>(visit(patient(phone, "Lost Answer", true), List.of(medicine("Cefixime", 10))));
        request.put("requestId", java.util.UUID.randomUUID().toString());
        JsonNode first = post("/api/v1/visits", clinic.doctor(), request).data();
        request.put("advice", "Added before saving again");
        JsonNode second = post("/api/v1/visits", clinic.doctor(), request).data();

        assertThat(second.path("visitId")).isEqualTo(first.path("visitId"));
        assertThat(second.path("prescriptionId")).isEqualTo(first.path("prescriptionId"));
        assertThat(jdbc.queryForList("SELECT advice FROM visit WHERE patient_id = ?::uuid", String.class,
                first.path("patientId").asText())).containsExactly("Added before saving again");

        request.put("patient", patient(newPhone(), "Someone Else", true));
        assertThat(post("/api/v1/visits", clinic.doctor(), request).status()).isEqualTo(400);
    }

    @Test
    void comingBackEarlyCancelsTheReminder() {
        TestClinic clinic = newClinic();
        Map<String, Object> person = patient(newPhone(), "Early Bird", true);
        String first = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30))))
                .data().path("visitId").asText();
        eventually(() -> assertThat(reminder(first)).containsEntry("status", "PENDING"));
        post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30)))).data();
        assertThat(reminder(first)).containsEntry("status", "CANCELLED").containsEntry("cancel_reason", "PATIENT_RETURNED");
    }

    @Test
    void reminderIsSentConfirmedAndStopEndsAllMessages() throws Exception {
        TestClinic clinic = newClinic();
        String phone = newPhone();
        Map<String, Object> person = patient(phone, "Reply Case", true);
        String visitId = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Telmisartan", 30))))
                .data().path("visitId").asText();
        sendReminderNow(visitId);
        assertThat(messagesTo(phone)).anySatisfy(m -> assertThat(m.getBodyAsString()).contains("follow_up_reminder"));

        patientSends(phone, "1");
        eventually(() -> assertThat(reminder(visitId)).containsEntry("status", "CONFIRMED"));
        patientSends(phone, "2");
        eventually(() -> assertThat(get("/api/v1/reminders?status=RESCHEDULE_REQUESTED", clinic.reception()).data()
                .path("totalElements").asInt()).isEqualTo(1));

        patientSends(phone, "Stop");
        eventually(() -> assertThat(jdbc.queryForList("""
                SELECT c.source FROM patient_consent c JOIN patient p ON p.id = c.patient_id
                WHERE p.phone = ? AND NOT c.granted""", String.class, phone)).containsExactly("PATIENT_REPLY_STOP"));
        int before = messagesTo(phone).size();
        // the ticked consent box on the next visit form must not undo the patient's STOP
        JsonNode next = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Telmisartan", 30)))).data();
        assertThat(next.path("messageStatus").asText()).isEqualTo("SKIPPED");
        eventually(() -> assertThat(notification(next.path("prescriptionId").asText()))
                .containsEntry("status", "SKIPPED").containsEntry("error_code", "NO_CONSENT"));
        assertThat(messagesTo(phone)).hasSize(before);
    }

    @Test
    void remindersAreListedInBothDirections() {
        TestClinic clinic = newClinic();
        for (int days : new int[]{20, 30}) {
            post("/api/v1/visits", clinic.doctor(), visit(patient(newPhone(), "Course " + (days == 20 ? "Short" : "Long"), true),
                    List.of(medicine("Metformin", days)))).data();
        }
        String path = "/api/v1/reminders?status=PENDING&newestFirst=";
        eventually(() -> assertThat(get(path + false, clinic.doctor()).data().path("totalElements").asInt()).isEqualTo(2));
        assertThat(get(path + false, clinic.doctor()).data().at("/items/0/patientName").asText()).isEqualTo("Course Short");
        assertThat(get(path + true, clinic.doctor()).data().at("/items/0/patientName").asText()).isEqualTo("Course Long");
    }

    @Test
    void doctorCanRescheduleAndCancelReminders() {
        TestClinic clinic = newClinic();
        String visitId = post("/api/v1/visits", clinic.doctor(),
                visit(patient(newPhone(), "Move Me", true), List.of(medicine("Atorvastatin", 30)))).data().path("visitId").asText();
        sendReminderNow(visitId);
        String path = "/api/v1/reminders/" + reminder(visitId).get("id");
        String later = OffsetDateTime.now().plusDays(3).toString();
        assertThat(patch(path, clinic.doctor(), Map.of("action", "RESCHEDULE", "scheduledAt", "2020-01-01T10:00:00Z"))
                .status()).isEqualTo(400);
        assertThat(patch(path, clinic.reception(), Map.of("action", "CANCEL")).status()).isEqualTo(403);
        assertThat(patch(path, clinic.doctor(), Map.of("action", "RESCHEDULE", "scheduledAt", later)).data()
                .path("status").asText()).isEqualTo("PENDING");
        sendReminderNow(visitId);   // a rescheduled reminder really goes out a second time
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification WHERE reference_id = ?", Integer.class,
                reminder(visitId).get("id"))).isEqualTo(2);
    }

    @Test
    void temporaryFailuresAreRetriedAndPermanentOnesAreListed() {
        TestClinic clinic = newClinic();
        String flaky = newPhone();
        String bad = newPhone();
        META.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathMatching("/v23.0/platform/messages"))
                .atPriority(1).inScenario(flaky).whenScenarioStateIs("Started").willSetStateTo("up")
                .withRequestBody(matchingJsonPath("$.to", equalTo(flaky.substring(1))))
                .willReturn(aResponse().withStatus(503)));
        var badStub = META.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathMatching("/v23.0/platform/messages"))
                .atPriority(1).withRequestBody(matchingJsonPath("$.to", equalTo(bad.substring(1))))
                .willReturn(aResponse().withStatus(400).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"code\":131026,\"message\":\"Message undeliverable\"}}")));

        String flakyRx = post("/api/v1/visits", clinic.doctor(), visit(patient(flaky, "Flaky", true),
                List.of(medicine("ORS", 3)))).data().path("prescriptionId").asText();
        String badRx = post("/api/v1/visits", clinic.doctor(), visit(patient(bad, "No WhatsApp", true),
                List.of(medicine("ORS", 3)))).data().path("prescriptionId").asText();
        eventually(() -> assertThat(notification(flakyRx)).containsEntry("status", "SENT").containsEntry("attempts", 2));
        eventually(() -> assertThat(notification(badRx)).containsEntry("status", "FAILED").containsEntry("attempts", 1));

        JsonNode failed = get("/api/v1/notifications?status=FAILED", clinic.admin()).data();
        assertThat(failed.path("totalElements").asInt()).isEqualTo(1);
        assertThat(failed.at("/items/0/errorCode").asText()).isEqualTo("131026");
        assertThat(failed.at("/items/0/recipient").asText()).contains("******");
        META.removeStub(badStub);

        // the number was wrong: once corrected, the failed message goes to the right one
        String corrected = newPhone();
        String patientId = jdbc.queryForObject("SELECT patient_id::text FROM prescription WHERE id = ?::uuid", String.class, badRx);
        put("/api/v1/patients/" + patientId, clinic.reception(), Map.of("phone", corrected, "fullName", "Right Name")).data();
        // renewed without anyone opening it, because the message takes the stored file
        eventually(() -> assertThat(jdbc.queryForObject("SELECT pdf_key FROM prescription WHERE id = ?::uuid", String.class, badRx)).isNotNull());
        assertThat(pdfText(get("/api/v1/prescriptions/" + badRx + "/pdf", clinic.doctor()).data().path("url").asText()))
                .contains("Right Name").doesNotContain("No WhatsApp");
        post("/api/v1/notifications/" + failed.at("/items/0/id").asText() + "/resend", clinic.admin(), null).data();
        eventually(() -> assertThat(notification(badRx)).containsEntry("status", "SENT"));
        assertThat(messagesTo(corrected)).singleElement()
                .satisfies(m -> assertThat(m.getBodyAsString()).contains("Right Name").doesNotContain("No WhatsApp"));
        assertThat(messagesTo(bad)).hasSize(1);
    }

    @Test
    void webhookRejectsForgedCalls() throws Exception {
        assertThat(webhook("{}", "wrong-secret")).isEqualTo(401);
        String verify = "/webhooks/whatsapp?hub.mode=subscribe&hub.challenge=42&hub.verify_token=";
        assertThat(get(verify + "nope", null).status()).isEqualTo(403);
        assertThat(new String(get(verify + "verify-me", null).raw())).isEqualTo("42");
    }

    @Test
    void masterDataSearchFindsPrefixesAndOwnMedicines() {
        TestClinic a = newClinic();
        TestClinic b = newClinic();
        for (int i = 0; i < 2; i++) {   // second round is served from the Redis cache
            assertThat(get("/api/v1/medicines/search?q=para", a.doctor()).data().toString()).contains("Crocin");
            assertThat(get("/api/v1/diseases/search?q=j06.9", a.doctor()).data().toString()).contains("upper respiratory");
        }
        assertThat(get("/api/v1/medicines/search?q=zzcustom", a.doctor()).data()).isEmpty();
        JsonNode own = post("/api/v1/medicines", a.doctor(), Map.of("brandName", "ZZCustom", "strength", "5 mg")).data();
        assertThat(get("/api/v1/medicines/search?q=zzcustom", a.doctor()).data()).hasSize(1);
        assertThat(get("/api/v1/medicines/search?q=zzcustom", b.doctor()).data()).isEmpty();
        var foreign = Map.<String, Object>of("medicineId", own.path("id").asLong(), "frequency", "1-0-1", "durationDays", 3);
        assertThat(post("/api/v1/visits", b.doctor(), visit(patient(newPhone(), "X", false), List.of(foreign))).status())
                .isEqualTo(400);
    }

    @Test
    void monthlyReportCountsExportsAndIsSent() throws Exception {
        TestClinic clinic = newClinic();
        Map<String, Object> ravi = patient(newPhone(), "Ravi", true);
        String visitId = post("/api/v1/visits", clinic.doctor(), visit(ravi, List.of(medicine("Paracetamol", 5))))
                .data().path("visitId").asText();
        post("/api/v1/visits", clinic.doctor(), visit(ravi, List.of(medicine("Paracetamol", 5)))).data();
        post("/api/v1/visits", clinic.doctor(), visit(patient(newPhone(), "Sita", true), List.of(medicine("ORS", 2)))).data();
        // an edited prescription must be counted once
        var edit = new java.util.HashMap<>(visit(ravi, List.of(medicine("Paracetamol", 6))));
        edit.remove("patient");
        put("/api/v1/visits/" + visitId, clinic.doctor(), edit).data();

        YearMonth month = YearMonth.now(IST);
        String path = "/api/v1/reports/doctor/monthly?month=" + month;
        JsonNode report = get(path, clinic.doctor()).data();
        assertThat(report.path("totalVisits").asInt()).isEqualTo(3);
        assertThat(report.path("uniquePatients").asInt()).isEqualTo(2);
        assertThat(report.path("newPatients").asInt()).isEqualTo(2);
        assertThat(report.path("consultationFees").asDouble()).isEqualTo(1500);
        assertThat(report.at("/topMedicines/0/name").asText()).isEqualTo("Paracetamol");
        assertThat(report.at("/topMedicines/0/count").asInt()).isEqualTo(2);
        assertThat(report.at("/topDiagnoses/0/sharePercent").asDouble()).isEqualTo(100);
        assertThat(report.at("/ageBands/0/count").asInt()).isEqualTo(2);
        assertThat(get(path, clinic.admin()).status()).isEqualTo(403);
        assertThat(get("/api/v1/reports/clinic/summary?from=" + month.atDay(1) + "&to=" + month.atEndOfMonth(),
                clinic.admin()).data().at("/doctors/0/visits").asInt()).isEqualTo(3);

        String export = "/api/v1/reports/doctor/monthly/export?month=" + month + "&format=";
        byte[] pdf = get(export + "pdf", clinic.doctor()).raw();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        java.nio.file.Files.write(java.nio.file.Path.of("target/sample-report.pdf"), pdf);
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(get(export + "xlsx", clinic.doctor()).raw()))) {
            assertThat(workbook.getSheet("Medicines").getRow(1).getCell(0).getStringCellValue()).isEqualTo("Paracetamol");
        }

        UUID doctorId = jdbc.queryForObject("SELECT doctor_id FROM doctor_clinic WHERE clinic_id = ?", UUID.class, clinic.id());
        for (int i = 0; i < 2; i++) {   // a redelivered command sends nothing twice
            TenantContext.run(clinic.id(), () -> reportService.generateAndSend(doctorId, month));
        }
        eventually(() -> assertThat(jdbc.queryForList(
                "SELECT channel || ' ' || status FROM notification WHERE clinic_id = ? AND reference_type = 'REPORT'",
                String.class, clinic.id())).containsExactlyInAnyOrder("WHATSAPP SENT", "EMAIL SENT"));
        assertThat(mail.sent).anySatisfy(m -> assertThat(m.getAllRecipients()[0]).hasToString(clinic.doctorEmail()));
    }

    @Test
    void patientsGetEmailsUnlessTheClinicUsesWhatsApp() throws Exception {
        TestClinic clinic = newClinic();
        assertThat(put("/api/v1/clinic/settings", clinic.admin(), settings(Map.of("patientChannel", "SMS"))).status()).isEqualTo(400);
        put("/api/v1/clinic/settings", clinic.admin(), settings(Map.of("patientChannel", "EMAIL"))).data();
        assertThat(login(clinic.doctorEmail(), PASSWORD).data().at("/user/patientChannel").asText()).isEqualTo("EMAIL");
        String phone = newPhone();
        String address = "ravi-" + phone.substring(3) + "@test.local";
        var person = new java.util.HashMap<>(patient(phone, "Ravi Kumar", true));

        // agreed, but no address yet: listed, and sent once the address is there
        JsonNode saved = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30)))).data();
        assertThat(saved.path("messageStatus").asText()).isEqualTo("SKIPPED");
        String rxId = saved.path("prescriptionId").asText();
        eventually(() -> assertThat(notification(rxId)).containsEntry("status", "SKIPPED").containsEntry("error_code", "NO_ADDRESS"));
        String patientPath = "/api/v1/patients/" + saved.path("patientId").asText();
        assertThat(put(patientPath, clinic.reception(), Map.of("phone", phone, "fullName", "Ravi Kumar", "email", "ravi@test")).status()).isEqualTo(400);
        put(patientPath, clinic.reception(), Map.of("phone", phone, "fullName", "Ravi Kumar", "email", address)).data();
        assertThat(get(patientPath, clinic.doctor()).data().path("messageConsent").asBoolean()).isTrue();
        post("/api/v1/notifications/" + notification(rxId).get("id") + "/resend", clinic.admin(), null).data();
        eventually(() -> assertThat(notification(rxId)).containsEntry("status", "SENT").containsEntry("channel", "EMAIL"));
        var prescription = mailsTo(address).getFirst();
        assertThat(prescription.getFrom()[0].toString()).contains("Clinic ").contains("no-reply@test.local");
        assertThat(mailText(prescription)).contains("Hello Ravi Kumar", "Dr. Asha Mehta", "+919800000000", "To stop these emails")
                .doesNotContain("dengue").doesNotContain("Reply 1");
        assertThat(((jakarta.mail.Multipart) prescription.getContent()).getBodyPart(1).getFileName()).isEqualTo("Prescription.pdf");
        assertThat(get("/api/v1/notifications", clinic.admin()).data().at("/items/0/recipient").asText()).isEqualTo("r******@test.local");

        String visitId = saved.path("visitId").asText();
        sendReminderNow(visitId);
        assertThat(mailsTo(address)).hasSize(2);
        assertThat(mailText(mailsTo(address).get(1))).contains("ends on").contains("contact the clinic").doesNotContain("Reply 1");
        assertThat(messagesTo(phone)).isEmpty();
        assertThat(get("/api/v1/reports/clinic/summary?from=" + LocalDate.now(IST) + "&to=" + LocalDate.now(IST),
                clinic.admin()).data().at("/messages/sent").asInt()).isEqualTo(2);

        // the box unticked ends the emails
        person.put("messageConsent", false);
        JsonNode next = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30)))).data();
        eventually(() -> assertThat(notification(next.path("prescriptionId").asText())).containsEntry("error_code", "NO_CONSENT"));
        assertThat(mailsTo(address)).hasSize(2);

        // consent to email is no consent to WhatsApp
        person.put("messageConsent", true);
        post("/api/v1/patients", clinic.reception(), person).data();
        put("/api/v1/clinic/settings", clinic.admin(), settings(Map.of())).data();
        assertThat(get(patientPath, clinic.doctor()).data().path("messageConsent").asBoolean()).isFalse();
    }

    @Test
    void sendAgainWorksRightAfterItWasRefusedAndDiagnosisIsPrintedOnlyIfWanted() throws Exception {
        TestClinic clinic = newClinic();
        put("/api/v1/clinic/settings", clinic.admin(), settings(Map.of("patientChannel", "EMAIL"))).data();
        String phone = newPhone();
        String address = "gita-" + phone.substring(3) + "@test.local";
        var person = new java.util.HashMap<>(patient(phone, "Gita Rao", true));
        JsonNode saved = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30)))).data();
        String diagnosis = get("/api/v1/visits/" + saved.path("visitId").asText(), clinic.doctor()).data().at("/diagnoses/0/name").asText();
        assertThat(diagnosis).isNotBlank();
        String rx = "/api/v1/prescriptions/" + saved.path("prescriptionId").asText();
        assertThat(post(rx + "/resend", clinic.doctor(), null).data().path("status").asText()).isEqualTo("SKIPPED");

        put("/api/v1/patients/" + saved.path("patientId").asText(), clinic.reception(),
                Map.of("phone", phone, "fullName", "Gita Rao", "email", address)).data();
        assertThat(post(rx + "/resend", clinic.doctor(), null).data().path("status").asText()).isNotEqualTo("SKIPPED");
        eventually(() -> assertThat(mailsTo(address)).isNotEmpty());
        assertThat(pdfText(get(rx + "/pdf", clinic.doctor()).data().path("url").asText())).contains("Metformin").doesNotContain(diagnosis);

        put("/api/v1/clinic/settings", clinic.admin(), settings(Map.of("patientChannel", "EMAIL", "includeDiagnosis", true))).data();
        JsonNode next = post("/api/v1/visits", clinic.doctor(), visit(person, List.of(medicine("Metformin", 30)))).data();
        assertThat(pdfText(get("/api/v1/prescriptions/" + next.path("prescriptionId").asText() + "/pdf", clinic.doctor())
                .data().path("url").asText())).contains(diagnosis);
    }

    private List<jakarta.mail.internet.MimeMessage> mailsTo(String address) {
        return mail.sent.stream().filter(m -> {
            try {
                return m.getAllRecipients()[0].toString().equals(address);
            } catch (jakarta.mail.MessagingException e) {
                throw new IllegalStateException(e);
            }
        }).toList();
    }

    private static String mailText(jakarta.mail.internet.MimeMessage message) throws Exception {
        Object content = message.getContent();
        while (content instanceof jakarta.mail.Multipart parts) content = parts.getBodyPart(0).getContent();
        return (String) content;
    }

    @Test
    void receptionCorrectsAPatient() {
        TestClinic clinic = newClinic();
        String phone = newPhone();
        JsonNode saved = post("/api/v1/visits", clinic.doctor(),
                visit(patient(phone, "Rvai Kumar", false), List.of(medicine("Cefixime", 10)))).data();
        String path = "/api/v1/patients/" + saved.path("patientId").asText();
        String pdfPath = "/api/v1/prescriptions/" + saved.path("prescriptionId").asText() + "/pdf";
        // several people opening it while the worker creates it
        assertThat(java.util.stream.IntStream.range(0, 6).parallel().map(i -> get(pdfPath, clinic.doctor()).status()).boxed().toList())
                .containsOnly(200);
        put(path + "/medical-info", clinic.doctor(), Map.of("allergies", "Penicillin", "bloodGroup", "O+")).data();
        assertThat(pdfText(get(pdfPath, clinic.doctor()).data().path("url").asText())).contains("Rvai Kumar");

        assertThat(get(path + "/summary", clinic.reception()).data().has("bloodGroup")).isFalse();
        String corrected = newPhone();
        put(path, clinic.reception(), Map.of("phone", corrected, "fullName", " Ravi  Kumar ")).data();

        JsonNode profile = get(path, clinic.doctor()).data();
        assertThat(profile.path("fullName").asText()).isEqualTo("Ravi Kumar");
        assertThat(profile.path("phone").asText()).isEqualTo(corrected);
        assertThat(profile.path("bloodGroup").asText()).as("not lost by a correction at reception").isEqualTo("O+");
        assertThat(profile.path("allergies").asText()).isEqualTo("Penicillin");
        assertThat(pdfText(get(pdfPath, clinic.doctor()).data().path("url").asText()))
                .contains("Ravi Kumar").doesNotContain("Rvai");

        JsonNode other = post("/api/v1/patients", clinic.reception(), patient(newPhone(), "Other", false)).data();
        assertThat(put("/api/v1/patients/" + other.path("id").asText(), clinic.reception(),
                Map.of("phone", corrected, "fullName", "ravi kumar")).status()).as("two records of one person").isEqualTo(409);

        TestClinic stranger = newClinic();
        assertThat(get(path + "/summary", stranger.reception()).status()).isEqualTo(404);
        assertThat(put(path, stranger.reception(), Map.of("phone", corrected, "fullName", "Xaver")).status()).isEqualTo(404);
        assertThat(get(path + "/summary", clinic.admin()).status()).isEqualTo(403);
    }

    @Test
    void familyMembersShareAPhone() {
        TestClinic clinic = newClinic();
        String phone = newPhone();
        String first = post("/api/v1/patients", clinic.reception(), patient(phone, "Parent", true)).data().path("id").asText();
        String again = post("/api/v1/patients", clinic.reception(), patient(phone, " parent ", true)).data().path("id").asText();
        JsonNode child = post("/api/v1/patients", clinic.reception(), patient(phone, "Child", true)).data();
        assertThat(again).isEqualTo(first);
        assertThat(child.path("mrn").asText()).isEqualTo("CLN-000002");
        assertThat(get("/api/v1/patients/search?phone=" + phone.substring(3), clinic.reception()).data()
                .path("totalElements").asInt()).isEqualTo(2);
        assertThat(get("/api/v1/patients/" + first, clinic.reception()).status())
                .as("reception has no access to the medical profile").isEqualTo(403);
    }
}
