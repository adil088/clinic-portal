package com.medconnect;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V3 rewrites patient data, so it is tested on a database that still has a patient shared by two clinics. */
class PatientPerClinicMigrationIT extends IntegrationTestBase {

    @Test
    void sharedPatientsAreSplitAndEveryRecordStaysWithItsClinic() {
        jdbc.execute("CREATE DATABASE before_v3");
        String url = POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/before_v3$1");
        var source = new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword());
        var db = new JdbcTemplate(source);
        Flyway.configure().dataSource(source).target("2").load().migrate();
        UUID shared = UUID.randomUUID();
        UUID single = UUID.randomUUID();
        for (UUID p : List.of(shared, single)) {
            db.update("INSERT INTO patient (id, phone, full_name, date_of_birth) VALUES (?, '+919876543210', 'P', '1990-05-05')", p);
        }
        UUID first = clinicWithRecords(db, shared, "2026-01-01");
        UUID second = clinicWithRecords(db, shared, "2026-02-01");
        UUID third = clinicWithRecords(db, single, "2026-03-01");

        Flyway.configure().dataSource(source).load().migrate();

        assertThat(patientOf(db, "clinic_patient", first)).isEqualTo(shared);
        assertThat(patientOf(db, "clinic_patient", third)).isEqualTo(single);
        UUID copy = patientOf(db, "clinic_patient", second);
        assertThat(copy).isNotEqualTo(shared);
        assertThat(db.queryForMap("SELECT phone, full_name, date_of_birth::text FROM patient WHERE id = ?", copy))
                .containsEntry("phone", "+919876543210").containsEntry("full_name", "P").containsEntry("date_of_birth", "1990-05-05");
        for (String table : List.of("patient_consent", "visit", "prescription", "reminder", "notification")) {
            assertThat(patientOf(db, table, first)).as(table).isEqualTo(shared);
            assertThat(patientOf(db, table, second)).as(table).isEqualTo(copy);
            assertThat(patientOf(db, table, third)).as(table).isEqualTo(single);
        }
        assertThatThrownBy(() -> db.update("INSERT INTO clinic_patient (id, clinic_id, patient_id, clinic_mrn) VALUES (gen_random_uuid(), ?, ?, 'X')",
                third, shared)).isInstanceOf(DuplicateKeyException.class);
    }

    private static UUID patientOf(JdbcTemplate db, String table, UUID clinic) {
        return db.queryForObject("SELECT patient_id FROM " + table + " WHERE clinic_id = ?", UUID.class, clinic);
    }

    private static UUID clinicWithRecords(JdbcTemplate db, UUID patient, String since) {
        UUID clinic = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID doctor = UUID.randomUUID();
        UUID visit = UUID.randomUUID();
        db.update("INSERT INTO clinic (id, name, type) VALUES (?, 'C', 'CLINIC')", clinic);
        db.update("INSERT INTO app_user (id, clinic_id, full_name, email, password_hash, role) VALUES (?, ?, 'D', ?, 'x', 'DOCTOR')", user, clinic, user.toString());
        db.update("INSERT INTO doctor (id, user_id, registration_no) VALUES (?, ?, '1')", doctor, user);
        db.update("INSERT INTO clinic_patient (id, clinic_id, patient_id, clinic_mrn, created_at) VALUES (gen_random_uuid(), ?, ?, '1', ?::timestamptz)", clinic, patient, since);
        db.update("INSERT INTO patient_consent (id, patient_id, clinic_id, channel, granted, source) VALUES (gen_random_uuid(), ?, ?, 'WHATSAPP', true, 'RECEPTION_FORM')", patient, clinic);
        db.update("INSERT INTO visit (id, clinic_id, patient_id, doctor_id, visit_type, visit_date) VALUES (?, ?, ?, ?, 'NEW', now())", visit, clinic, patient, doctor);
        db.update("INSERT INTO prescription (id, clinic_id, visit_id, patient_id, doctor_id, start_date, end_date) VALUES (gen_random_uuid(), ?, ?, ?, ?, now(), now())", clinic, visit, patient, doctor);
        db.update("INSERT INTO reminder (id, clinic_id, patient_id, doctor_id, visit_id, type, due_date, scheduled_at) VALUES (gen_random_uuid(), ?, ?, ?, ?, 'FOLLOW_UP_VISIT', now(), now())", clinic, patient, doctor, visit);
        db.update("INSERT INTO notification (id, clinic_id, patient_id, visit_id, recipient, channel, template_code, language, payload, reference_type, reference_id, status, idempotency_key) VALUES (gen_random_uuid(), ?, ?, ?, 'x', 'WHATSAPP', 'PRESCRIPTION_SHARED', 'en', '{}', 'PRESCRIPTION', gen_random_uuid(), 'SENT', ?)", clinic, patient, visit, visit.toString());
        return clinic;
    }
}
