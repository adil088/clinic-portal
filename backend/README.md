# Clinic Portal: backend

Spring Boot 3.5 / Java 21 modular monolith, built from `docs/Clinic Portal - Architecture (HLD and LLD).md`.

## Run locally

Needs Docker and JDK 21 or newer.

```bash
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

| What | Where |
| --- | --- |
| API and Swagger UI | http://localhost:8080/swagger-ui.html |
| First login (super admin) | `admin@medconnect.local` / `ChangeMe#12345` |
| Outgoing email | http://localhost:8025 |
| RabbitMQ console | http://localhost:15672 (`medconnect` / `medconnect`) |
| Health and metrics | http://localhost:8081/actuator/health, `/actuator/prometheus` |

The `dev` profile only logs WhatsApp and SMS messages. Postgres is on host port 5433 and Redis on 6380, to stay
clear of other local installs.

Each role has its own sign-in, which refuses the others: `POST /auth/login/super-admin`, `/auth/login/clinic-admin`,
`/auth/login/doctor` and `/auth/login/receptionist`. Wrong passwords count together for all four.

Admins sign in with a password and a code from an authenticator app; the answer to their first sign-in has
a key to add to the app, and `POST /auth/login/verify` takes the code. Without an app, `oathtool --totp -b <key>` prints it.

Typical first steps: log in as super admin, `POST /admin/clinics`, log in as the clinic admin, `POST /clinic/users`
to add a doctor, log in as the doctor, `POST /visits`.

## Test

```bash
mvn test      # unit tests, a few seconds
mvn verify    # plus integration tests against real Postgres, RabbitMQ, Redis and S3 (needs Docker)
```

## Production settings

[`deploy/README.md`](../deploy/README.md) sets all of this up on AWS.

There are no defaults for these, so a missing one stops the app at startup:

`DB_URL` `DB_USERNAME` `DB_PASSWORD` `REDIS_HOST` `RABBITMQ_HOST` `RABBITMQ_USERNAME` `RABBITMQ_PASSWORD` `MAIL_HOST`
`EMAIL_FROM` `S3_BUCKET` `JWT_SECRET` `FIELD_ENCRYPTION_KEY` `WHATSAPP_PHONE_NUMBER_ID` `WHATSAPP_ACCESS_TOKEN`
`WHATSAPP_APP_SECRET` `WHATSAPP_VERIFY_TOKEN`

- Create each of the two keys with `openssl rand -base64 32`. **Losing `FIELD_ENCRYPTION_KEY` makes clinical notes,
  allergies and chronic notes unreadable for good, and locks every admin out.** Back it up separately from the database.
- `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` create the first super admin; remove them afterwards.
- Sign in as the super admin at once: whoever has the password first sets up the authenticator app. Keep the server's
  clock synchronised, or codes are refused.
- A clinic admin who lost phone and recovery codes is reset by a super admin (**Admin lost phone** in the portal). For
  the only super admin that takes the database: `UPDATE app_user SET totp_secret = NULL WHERE email = '...';` and
  `DELETE FROM recovery_code` for that user.
- Behind a trusted proxy set `FORWARD_HEADERS_STRATEGY=native`, otherwise audit entries and login limits see the
  proxy's IP address. Never expose port 8081.
- Register every template of the `message_template` table with Meta, in English and Hindi, under its
  `provider_template` name. Prescription and report templates need a document header; the follow-up templates can
  have quick-reply buttons.
- The proxy must pass the original `Host` header on, or browser calls are rejected as cross-origin.
- Patients get emails unless `clinic_setting.patient_channel` is `WHATSAPP`; the rest of the Meta setup is needed only then.
  A patient agrees to each channel separately, so after a change everyone has to be asked again.
- Point Meta's webhook at `https://<host>/webhooks/whatsapp`.

## How it fits together

`POST /visits` stores the visit, prescription and an outbox event in one transaction. `OutboxPublisher` relays the
event to RabbitMQ; workers then create the PDF, send the message and schedule the reminder. Every worker step can
safely run twice.

Rules to keep when adding code:

- **Tenant isolation.** Clinic-owned entities extend `TenantAwareEntity`, which filters JPA queries and `findById` by
  clinic. Native SQL and `JdbcTemplate` bypass that filter and must name `clinic_id` themselves.
- **Queue messages** go through `OutboxService`, never straight to RabbitMQ.
- **No patient data in logs.** Mask phone numbers with `PhoneUtil.mask`.
- **Modules** use each other's services, not repositories.

## Differences from the architecture document

- **A patient record belongs to one clinic**; the document has one shared by all clinics. Shared, any clinic that knew
  a name and phone could read the birth date and redirect another clinic's prescriptions by changing the phone.
  A future patient app can still find someone's records in all clinics by their verified phone number.
- An edited prescription is a new row and the old one becomes `SUPERSEDED`, so `prescription.visit_id` is unique only
  among current rows. The document's plain `UNIQUE` would have made edits impossible.
- Two extra templates: `PRESCRIPTION_REVISED`, and `FOLLOW_UP_VISIT` for an explicit follow-up date.
- Reminders also have the status `RESCHEDULE_REQUESTED` (patient replied 2).
- A consent tick on a form does not undo a patient's STOP; `POST /patients/{id}/consents` does.
- Report queries leave out superseded prescriptions and count reminders per doctor, not per clinic.
- PDFs are uploaded to WhatsApp as media instead of linked, so the bucket can stay private.
- Mapping is hand-written (no MapStruct), and JWTs use Spring Security's resource server support.

## Not built yet

- A real SMS provider. The fallback logic exists, but without a sender SMS messages are marked `SKIPPED`.
- Hindi or other non-Latin text in **PDFs**: the built-in font cannot draw it. WhatsApp messages are fine.
- One login works for one clinic; a doctor at two clinics needs two accounts.
- Two-factor login for doctors and receptionists, patient data erasure, read replica for reports, generic versus brand share in reports.
- Full ICD-10 and medicine lists; `V2__master_data.sql` holds a small starter set.
