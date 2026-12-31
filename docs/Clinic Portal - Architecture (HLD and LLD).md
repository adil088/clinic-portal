# Clinic Portal with WhatsApp Reminders - Architecture (HLD and LLD)

Dec 15, 2026 · @Aadil

## Overview

The system is a multi-tenant SaaS portal: each hospital or clinic is a tenant, doctors record visits and prescriptions, and patients receive them on WhatsApp with an automatic follow-up reminder 2 days before the prescription ends. Doctors get a monthly report of visits, diagnoses and medicines. The backend is a Spring Boot modular monolith that can be split into microservices later.

**Actors**

| Actor | What they do |
| --- | --- |
| Super admin (you, the SaaS owner) | Onboards clinics, manages plans and billing, watches WhatsApp usage |
| Clinic admin | Manages doctors, staff, clinic profile, WhatsApp templates, reminder settings |
| Doctor | Registers and searches patients, records visits, diagnoses, prescriptions; views reports |
| Receptionist / staff | Registers patients, books appointments, marks arrival |
| Patient | Receives WhatsApp messages and PDF prescriptions; replies to confirm or reschedule |

**In scope for v1**

- Clinic onboarding, users and roles
- Patient registry (one patient can visit many clinics; each clinic sees only its own records)
- Visits with symptoms, vitals, diagnosis (ICD-10 codes optional), notes
- Prescriptions with medicines, dosage, frequency, duration; PDF generation
- WhatsApp delivery of the visit summary and prescription PDF
- Follow-up reminder at `prescription end date - N days` (default N = 2, so day 18 of a 20-day course)
- Monthly doctor report (dashboard + PDF/Excel), auto-sent on the 1st of every month

**Non-functional requirements**

| Requirement | Target |
| --- | --- |
| Scale (year 1) | 500 clinics, 2,000 doctors, \~1M visits/year, \~3M WhatsApp messages/year |
| API latency | p95 < 300 ms for normal reads and writes |
| Message delivery | Send within 1 minute of prescription save; retries with backoff on failure |
| Reminder accuracy | Sent on the scheduled day within the clinic's allowed window (e.g. 9 AM to 8 PM IST) |
| Availability | 99.9% |
| Data isolation | Tenant id on every row and every query; no cross-clinic reads |
| Privacy | Health data encrypted at rest and in transit; audit log of every read and write of patient data; patient consent recorded before any WhatsApp message |

## High-level architecture

The doctor's save request only writes to PostgreSQL; PDF generation, WhatsApp sending and reminder scheduling happen asynchronously through RabbitMQ, so a slow or failing WhatsApp API never slows the doctor down.

*Diagram: Portals call one Spring Boot app; messages leave only through the queue (high-level architecture · portals, app modules, data stores, WhatsApp)*

+ Doctor portal · React PWA, desktop + mobile
+ Admin portal · Clinic admin + super admin
+ Patient on WhatsApp · gets PDFs, replies 1/2/STOP
+ API gateway / Nginx: TLS, JWT check, rate limit
+ Spring Boot 3 app (modular monolith)
  + auth
  + tenant
  + patient
  + visit
  + prescription
  + notification (highlighted)
  + audit
  + report
  + reminder
+ WhatsApp Cloud API · or a BSP like Gupshup
+ Email and SMS · reports, fallback channel
+ PostgreSQL · main + replica
+ Redis · cache, locks
+ RabbitMQ · event queues
+ S3 storage · PDF files
+ Doctor portal → API gateway / Nginx: TLS, JWT check, rate limit
+ Admin portal → API gateway / Nginx: TLS, JWT check, rate limit
+ API gateway / Nginx: TLS, JWT check, rate limit → Spring Boot 3 app (modular monolith)
+ Spring Boot 3 app (modular monolith) → PostgreSQL
+ Spring Boot 3 app (modular monolith) → Redis
+ Spring Boot 3 app (modular monolith) → RabbitMQ
+ Spring Boot 3 app (modular monolith) → S3 storage
+ Spring Boot 3 app (modular monolith) ↔ WhatsApp Cloud API
+ Spring Boot 3 app (modular monolith) → Email and SMS
+ WhatsApp Cloud API ↔ Patient on WhatsApp: PDF out, replies in

The notification module (highlighted) is the only part that talks to WhatsApp: it sends template messages and PDFs, and receives delivery statuses and patient replies through signed webhooks.

- **Clients:** React doctor portal (works on a phone or tablet in the consultation room) and admin portal. Patients use no app, only WhatsApp.
- **Gateway:** Nginx or Spring Cloud Gateway terminates TLS, applies rate limits and routes `/api/**` and `/webhooks/**`.
- **App:** stateless Spring Boot instances, scaled horizontally; schedulers inside it coordinate with ShedLock.
- **PostgreSQL:** system of record; a read replica serves reports.
- **Redis:** medicine/disease autocomplete cache, OTPs, rate-limit buckets, distributed locks.
- **RabbitMQ:** queues `visit.completed`, `notification.whatsapp`, `reminder.due`, `report.generate`, each with retry and dead-letter queues.
- **S3:** prescription and report PDFs, served through short-lived pre-signed links.

## Tech stack

| Layer | Choice | Why |
| --- | --- | --- |
| Language / framework | Java 21, Spring Boot 3.x | Virtual threads, records, mature ecosystem |
| Security | Spring Security 6 + JWT (access 15 min, refresh 30 min, sign-out after 10 min without activity), BCrypt | Stateless auth, role and tenant claims in token |
| Persistence | Spring Data JPA (Hibernate), PostgreSQL 16 | Relational data, JSONB for flexible vitals, strong reporting SQL |
| Migrations | Flyway | Versioned schema |
| Cache / locks / rate limit | Redis | Patient lookup cache, OTP, distributed locks for schedulers |
| Messaging | RabbitMQ (or Kafka at larger scale) | Decouples WhatsApp sending from the doctor's save request; retries + dead-letter queue |
| Scheduler | Spring `@Scheduled` + ShedLock (v1), Quartz clustered (later) | Reminder polling and monthly reports run once across many instances |
| WhatsApp | Meta WhatsApp Cloud API (direct) or a BSP such as Gupshup / Interakt / AiSensy | Template messages, document (PDF) messages, delivery webhooks |
| PDF | OpenPDF or Flying Saucer (HTML + Thymeleaf to PDF) | Prescription and report PDFs |
| Excel | Apache POI | Report export |
| File storage | AWS S3 / MinIO, pre-signed URLs | Prescription PDFs, lab reports |
| Mapping / validation | MapStruct, Jakarta Validation | Clean DTO mapping |
| API docs | springdoc-openapi (Swagger UI) | Contract for the React frontend |
| Observability | Micrometer + Prometheus + Grafana, ELK / Loki for logs, OpenTelemetry tracing | Monitor message failures and latency |
| Frontend | React + TypeScript (doctor portal), PWA for mobile use | Fits your existing React skills |
| Deployment | Docker, Kubernetes (or ECS), Nginx / Spring Cloud Gateway, GitHub Actions CI/CD | Horizontal scaling |

## Modules

Start as a **modular monolith**: one deployable, separate packages with clear interfaces, each module owning its tables. The notification and reporting modules are the first to split out into their own services when load grows, because they are async and bursty.

| Module | Responsibilities | Owns tables |
| --- | --- | --- |
| `auth` | Login, JWT issue/refresh, password reset, OTP, roles and permissions | `app_user`, `role`, `refresh_token` |
| `tenant` | Clinic onboarding, clinic settings, subscription plan, WhatsApp config per clinic | `clinic`, `clinic_setting`, `subscription` |
| `doctor` | Doctor profile, specialisation, registration number, signature image, clinic mapping | `doctor`, `doctor_clinic` |
| `patient` | Patient registry, search by phone, consent, clinic-patient link | `patient`, `clinic_patient`, `patient_consent` |
| `visit` | Visit (encounter) lifecycle, vitals, symptoms, diagnosis | `visit`, `visit_diagnosis`, `disease_master` |
| `prescription` | Prescription + items, medicine master, PDF generation, end-date calculation | `prescription`, `prescription_item`, `medicine_master` |
| `notification` | Outbox, WhatsApp/SMS/email adapters, templates, delivery status webhooks, retries | `notification`, `message_template`, `outbox_event` |
| `reminder` | Creates, reschedules, cancels and dispatches follow-up reminders | `reminder` |
| `report` | Aggregations, monthly report snapshots, PDF/Excel export, dashboard APIs | `monthly_report` |
| `audit` | Who read or changed which patient record, when, from where | `audit_log` |
| `common` | Base entity, tenant context, exceptions, pagination, utilities | — |

**Module rules:** modules talk through service interfaces or Spring application events, never by reaching into another module's repository. Example: `PrescriptionService` publishes `PrescriptionCreatedEvent`; `notification` and `reminder` listen to it. This keeps the later split into microservices a deployment change, not a rewrite.

## Key flows

Three flows carry the product: the visit save on day 1, the follow-up reminder 2 days before the course ends, and the monthly report on the 1st.

*Diagram: The doctor's save returns at once; everything after it runs from the queue (key flows · visit save, follow-up reminder, monthly report)*

+ Doctor portal
+ Spring Boot
+ PostgreSQL
+ Queue workers
+ WhatsApp
+ Day 1: doctor saves the visit
+ Doctor portal → Spring Boot: POST /visits
+ Spring Boot → PostgreSQL: save visit, Rx, outbox
+ Spring Boot ⇢ Doctor portal: 201 Created
+ PostgreSQL → Queue workers: outbox relay publishes
+ Queue workers → PostgreSQL: PDF to S3, reminder row
+ Queue workers → WhatsApp: Rx template + PDF
+ WhatsApp ⇢ Queue workers: delivered / read
+ Day 18 of a 20-day course, 10:00 AM
+ Queue workers → PostgreSQL: poll due, SKIP LOCKED
+ Queue workers → WhatsApp: follow-up reminder (highlighted)
+ WhatsApp ⇢ Queue workers: patient replies 1
+ 1st of each month, 06:00 AM
+ Queue workers → PostgreSQL: aggregate last month
+ Queue workers → WhatsApp: report PDF to doctor

Only the first three steps happen while the doctor waits; everything below them runs from the queue and can be retried without the doctor noticing.

**Edge cases to handle**

- Patient returns before day 18: the new visit cancels the pending follow-up reminder for the same patient and doctor.
- Doctor edits the prescription within 24 h: old prescription becomes `SUPERSEDED`, its reminder is cancelled, a corrected PDF is sent with a "revised" note.
- Course shorter than the reminder gap (e.g. 2-day course with N = 2): reminder goes out the next morning, or is skipped, per clinic setting.
- No WhatsApp consent or number not on WhatsApp: mark notification `SKIPPED` / `FAILED` and fall back to SMS if enabled.
- Several family members on one phone: messages always name the patient, so a parent can tell which child's prescription arrived.

## Database schema (PostgreSQL)

Every tenant-owned table carries `clinic_id`, plus `created_at`, `updated_at`, `created_by`, `version` (optimistic locking) and `deleted` (soft delete). Primary keys are `UUID` so ids are not guessable in URLs and WhatsApp links. Patient identity is global (keyed by phone), while clinical data (visits, prescriptions) is always clinic-scoped.

**Relationships**

- `clinic` 1–N `app_user`, 1–N `clinic_patient`, N–N `doctor` (via `doctor_clinic`)
- `patient` 1–N `clinic_patient` (same person can visit several clinics), 1–N `patient_consent`
- `visit` N–1 `patient`, N–1 `doctor`, N–1 `clinic`; 1–N `visit_diagnosis`; 1–1 `prescription`
- `prescription` 1–N `prescription_item` (each N–1 `medicine_master`), 1–N `reminder`
- `notification` N–1 `patient`, optional link to `visit` / `prescription` / `reminder`
- `monthly_report` N–1 `doctor` (one row per doctor per clinic per month)

**Core tables**

```sql
CREATE TABLE clinic (
    id               UUID PRIMARY KEY,
    name             VARCHAR(200) NOT NULL,
    type             VARCHAR(20)  NOT NULL,          -- HOSPITAL | CLINIC
    registration_no  VARCHAR(100),
    phone            VARCHAR(15),
    email            VARCHAR(150),
    address_line     VARCHAR(300),
    city             VARCHAR(100),
    state            VARCHAR(100),
    pincode          VARCHAR(10),
    logo_url         VARCHAR(500),
    timezone         VARCHAR(50)  NOT NULL DEFAULT 'Asia/Kolkata',
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | SUSPENDED
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE clinic_setting (
    clinic_id                 UUID PRIMARY KEY REFERENCES clinic(id),
    reminder_days_before      INT     NOT NULL DEFAULT 2,
    reminder_send_hour        INT     NOT NULL DEFAULT 10,   -- 10 AM clinic time
    quiet_hours_start         INT     NOT NULL DEFAULT 20,
    quiet_hours_end           INT     NOT NULL DEFAULT 9,
    whatsapp_enabled          BOOLEAN NOT NULL DEFAULT TRUE,
    whatsapp_phone_number_id  VARCHAR(50),                   -- if clinic uses its own WABA number
    default_language          VARCHAR(10) NOT NULL DEFAULT 'en' -- en | hi
);

CREATE TABLE app_user (
    id             UUID PRIMARY KEY,
    clinic_id      UUID REFERENCES clinic(id),     -- NULL for SUPER_ADMIN
    full_name      VARCHAR(150) NOT NULL,
    email          VARCHAR(150) NOT NULL UNIQUE,
    phone          VARCHAR(15),
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(30)  NOT NULL,           -- SUPER_ADMIN | CLINIC_ADMIN | DOCTOR | RECEPTIONIST
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    last_login_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE doctor (
    id                 UUID PRIMARY KEY,
    user_id            UUID NOT NULL UNIQUE REFERENCES app_user(id),
    specialization     VARCHAR(100),
    qualification      VARCHAR(200),
    registration_no    VARCHAR(50) NOT NULL,         -- medical council registration
    signature_url      VARCHAR(500),
    consultation_fee   NUMERIC(10,2)
);

CREATE TABLE doctor_clinic (
    doctor_id  UUID REFERENCES doctor(id),
    clinic_id  UUID REFERENCES clinic(id),
    PRIMARY KEY (doctor_id, clinic_id)
);

CREATE TABLE patient (
    id             UUID PRIMARY KEY,
    phone          VARCHAR(15)  NOT NULL,           -- E.164, e.g. +919876543210
    full_name      VARCHAR(150) NOT NULL,
    gender         VARCHAR(10),
    date_of_birth  DATE,
    blood_group    VARCHAR(5),
    abha_id        VARCHAR(20),                     -- optional ABDM health id
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- one phone can belong to a family (parent + children), so phone is NOT unique
CREATE INDEX idx_patient_phone ON patient(phone);

CREATE TABLE clinic_patient (
    id               UUID PRIMARY KEY,
    clinic_id        UUID NOT NULL REFERENCES clinic(id),
    patient_id       UUID NOT NULL REFERENCES patient(id),
    clinic_mrn       VARCHAR(30) NOT NULL,          -- clinic's own patient number, e.g. CLN-000123
    allergies        TEXT,
    chronic_notes    TEXT,
    first_visit_at   TIMESTAMPTZ,
    last_visit_at    TIMESTAMPTZ,
    UNIQUE (clinic_id, patient_id),
    UNIQUE (clinic_id, clinic_mrn)
);

CREATE TABLE patient_consent (
    id            UUID PRIMARY KEY,
    patient_id    UUID NOT NULL REFERENCES patient(id),
    clinic_id     UUID NOT NULL REFERENCES clinic(id),
    channel       VARCHAR(20) NOT NULL,            -- WHATSAPP | SMS | EMAIL
    granted       BOOLEAN NOT NULL,
    source        VARCHAR(30) NOT NULL,            -- RECEPTION_FORM | WHATSAPP_OPT_IN | PATIENT_REPLY_STOP
    recorded_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE disease_master (
    id         BIGSERIAL PRIMARY KEY,
    icd10_code VARCHAR(10) UNIQUE,
    name       VARCHAR(200) NOT NULL,
    category   VARCHAR(100)
);

CREATE TABLE medicine_master (
    id              BIGSERIAL PRIMARY KEY,
    clinic_id       UUID REFERENCES clinic(id),     -- NULL = global list, else clinic's custom medicine
    brand_name      VARCHAR(200) NOT NULL,
    generic_name    VARCHAR(200),
    form            VARCHAR(30),                    -- TABLET | SYRUP | CAPSULE | INJECTION | OINTMENT
    strength        VARCHAR(50),                    -- 500 mg
    manufacturer    VARCHAR(150)
);
CREATE INDEX idx_medicine_name ON medicine_master USING gin (to_tsvector('simple', brand_name || ' ' || coalesce(generic_name,'')));

CREATE TABLE visit (
    id               UUID PRIMARY KEY,
    clinic_id        UUID NOT NULL REFERENCES clinic(id),
    patient_id       UUID NOT NULL REFERENCES patient(id),
    doctor_id        UUID NOT NULL REFERENCES doctor(id),
    visit_type       VARCHAR(20) NOT NULL,          -- NEW | FOLLOW_UP | EMERGENCY
    visit_date       TIMESTAMPTZ NOT NULL,
    chief_complaint  TEXT,
    symptoms         TEXT,
    vitals           JSONB,                         -- {"bp":"120/80","pulse":72,"tempF":98.6,"weightKg":70,"spo2":98}
    clinical_notes   TEXT,
    advice           TEXT,                          -- diet, rest, tests
    follow_up_date   DATE,                          -- doctor can override computed date
    status           VARCHAR(20) NOT NULL DEFAULT 'COMPLETED', -- DRAFT | COMPLETED | CANCELLED
    parent_visit_id  UUID REFERENCES visit(id),     -- links a follow-up to the original visit
    created_by       UUID REFERENCES app_user(id),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    version          INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_visit_doctor_date  ON visit(clinic_id, doctor_id, visit_date);
CREATE INDEX idx_visit_patient      ON visit(clinic_id, patient_id, visit_date DESC);

CREATE TABLE visit_diagnosis (
    id            BIGSERIAL PRIMARY KEY,
    visit_id      UUID NOT NULL REFERENCES visit(id),
    disease_id    BIGINT REFERENCES disease_master(id),
    free_text     VARCHAR(300),                     -- when doctor types a diagnosis not in master
    is_primary    BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_diag_visit ON visit_diagnosis(visit_id);

CREATE TABLE prescription (
    id               UUID PRIMARY KEY,
    clinic_id        UUID NOT NULL REFERENCES clinic(id),
    visit_id         UUID NOT NULL UNIQUE REFERENCES visit(id),
    patient_id       UUID NOT NULL REFERENCES patient(id),
    doctor_id        UUID NOT NULL REFERENCES doctor(id),
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,                 -- max(start_date + item.duration_days - 1)
    pdf_url          VARCHAR(500),
    status           VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | COMPLETED | CANCELLED | SUPERSEDED
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE prescription_item (
    id               BIGSERIAL PRIMARY KEY,
    prescription_id  UUID NOT NULL REFERENCES prescription(id),
    medicine_id      BIGINT REFERENCES medicine_master(id),
    medicine_name    VARCHAR(200) NOT NULL,         -- snapshot, so later master edits don't change history
    dosage           VARCHAR(50),                   -- 1 tablet / 5 ml
    frequency        VARCHAR(20) NOT NULL,          -- 1-0-1 (morning-afternoon-night)
    timing           VARCHAR(30),                   -- AFTER_FOOD | BEFORE_FOOD | BEDTIME
    duration_days    INT NOT NULL CHECK (duration_days > 0),
    quantity         INT,
    instructions     VARCHAR(300)
);
CREATE INDEX idx_item_medicine ON prescription_item(medicine_id);

CREATE TABLE reminder (
    id                UUID PRIMARY KEY,
    clinic_id         UUID NOT NULL REFERENCES clinic(id),
    patient_id        UUID NOT NULL REFERENCES patient(id),
    prescription_id   UUID REFERENCES prescription(id),
    visit_id          UUID REFERENCES visit(id),
    type              VARCHAR(30) NOT NULL,         -- FOLLOW_UP_VISIT | MEDICINE_DOSE | REFILL | LAB_TEST
    scheduled_at      TIMESTAMPTZ NOT NULL,
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING | QUEUED | SENT | CONFIRMED | FAILED | CANCELLED
    attempts          INT NOT NULL DEFAULT 0,
    sent_at           TIMESTAMPTZ,
    cancel_reason     VARCHAR(100),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    version           INT NOT NULL DEFAULT 0
);
-- the scheduler's hot query: due & pending
CREATE INDEX idx_reminder_due ON reminder(scheduled_at) WHERE status = 'PENDING';

CREATE TABLE message_template (
    id                 BIGSERIAL PRIMARY KEY,
    code               VARCHAR(50) NOT NULL,        -- PRESCRIPTION_SHARED | FOLLOW_UP_REMINDER | MONTHLY_REPORT
    language           VARCHAR(10) NOT NULL,
    provider_template  VARCHAR(100) NOT NULL,       -- name approved in Meta Business Manager
    body_preview       TEXT,
    param_count        INT NOT NULL,
    UNIQUE (code, language)
);

CREATE TABLE notification (
    id                   UUID PRIMARY KEY,
    clinic_id            UUID NOT NULL REFERENCES clinic(id),
    patient_id           UUID REFERENCES patient(id),
    recipient_phone      VARCHAR(15) NOT NULL,
    channel              VARCHAR(20) NOT NULL,      -- WHATSAPP | SMS | EMAIL
    template_code        VARCHAR(50) NOT NULL,
    payload              JSONB NOT NULL,            -- template params + document url
    reference_type       VARCHAR(30),               -- VISIT | PRESCRIPTION | REMINDER | REPORT
    reference_id         UUID,
    status               VARCHAR(20) NOT NULL,      -- PENDING | SENT | DELIVERED | READ | FAILED
    provider_message_id  VARCHAR(100) UNIQUE,       -- wamid from WhatsApp
    error_code           VARCHAR(50),
    error_message        VARCHAR(500),
    attempts             INT NOT NULL DEFAULT 0,
    idempotency_key      VARCHAR(100) NOT NULL UNIQUE, -- e.g. PRESCRIPTION:<id>:WHATSAPP
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at              TIMESTAMPTZ,
    delivered_at         TIMESTAMPTZ,
    read_at              TIMESTAMPTZ
);
CREATE INDEX idx_notif_clinic_date ON notification(clinic_id, created_at);

CREATE TABLE outbox_event (
    id              BIGSERIAL PRIMARY KEY,
    aggregate_type  VARCHAR(50) NOT NULL,
    aggregate_id    UUID NOT NULL,
    event_type      VARCHAR(50) NOT NULL,           -- PRESCRIPTION_CREATED | VISIT_COMPLETED
    payload         JSONB NOT NULL,
    published       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_outbox_unpublished ON outbox_event(id) WHERE published = FALSE;

CREATE TABLE monthly_report (
    id              UUID PRIMARY KEY,
    clinic_id       UUID NOT NULL REFERENCES clinic(id),
    doctor_id       UUID NOT NULL REFERENCES doctor(id),
    report_month    DATE NOT NULL,                  -- first day of month, e.g. 2026-11-01
    summary         JSONB NOT NULL,                 -- precomputed totals, top diseases, top medicines
    pdf_url         VARCHAR(500),
    excel_url       VARCHAR(500),
    generated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (clinic_id, doctor_id, report_month)
);

CREATE TABLE audit_log (
    id           BIGSERIAL PRIMARY KEY,
    clinic_id    UUID,
    user_id      UUID,
    action       VARCHAR(30) NOT NULL,             -- VIEW | CREATE | UPDATE | DELETE | EXPORT | LOGIN
    entity_type  VARCHAR(50) NOT NULL,
    entity_id    VARCHAR(50),
    ip_address   VARCHAR(45),
    details      JSONB,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_entity ON audit_log(entity_type, entity_id);
```

**Indexing and growth notes**

- Partition `visit`, `notification` and `audit_log` by month (PostgreSQL declarative partitioning) once they cross \~10M rows.
- Consider PostgreSQL Row-Level Security on `clinic_id` as a second line of defence behind the application-level tenant filter.
- Encrypt sensitive free-text columns (`clinical_notes`, `chronic_notes`, `allergies`) at the application layer with a JPA `AttributeConverter` + AES-GCM, key in AWS KMS / Vault.

## Low-level design

### Package structure (package-by-module, layered inside)

```text
com.medconnect
├── MedConnectApplication.java
├── common
│   ├── entity/BaseEntity.java, TenantAwareEntity.java
│   ├── tenant/TenantContext.java, TenantFilter.java, TenantHibernateFilterAspect.java
│   ├── exception/GlobalExceptionHandler.java, BusinessException.java, ErrorCode.java
│   ├── dto/ApiResponse.java, PageResponse.java
│   └── util/PhoneUtil.java, DateUtil.java
├── auth
│   ├── controller/AuthController.java
│   ├── service/AuthService.java, JwtService.java
│   ├── security/SecurityConfig.java, JwtAuthFilter.java, CustomUserDetailsService.java
│   └── entity, repository, dto
├── tenant          (ClinicController, ClinicService, ClinicSettingService ...)
├── doctor
├── patient         (PatientController, PatientService, ConsentService ...)
├── visit           (VisitController, VisitService, VisitMapper ...)
├── prescription    (PrescriptionService, PrescriptionPdfGenerator, EndDateCalculator ...)
├── notification
│   ├── service/NotificationService.java, OutboxPublisher.java
│   ├── consumer/NotificationConsumer.java
│   ├── channel/MessageChannelSender.java (interface)
│   │         WhatsAppCloudSender.java, GupshupSender.java, SmsSender.java
│   ├── webhook/WhatsAppWebhookController.java
│   └── template/TemplateResolver.java
├── reminder        (ReminderService, ReminderScheduler, ReminderPolicy ...)
├── report          (ReportController, ReportService, MonthlyReportJob, ReportPdfExporter, ReportExcelExporter)
└── audit           (AuditAspect, @Audited, AuditLogService)
```

### Key classes and their jobs

| Class | Responsibility | Pattern |
| --- | --- | --- |
| `TenantContext` | Holds current `clinicId` in a `ThreadLocal` (or `ScopedValue` on Java 21) from the JWT | Context object |
| `TenantFilter` + Hibernate `@Filter("tenantFilter")` | Adds `clinic_id = :clinicId` to every query automatically | Interceptor |
| `VisitService.completeVisit()` | Saves visit + diagnosis + prescription in one transaction, writes outbox event | Transactional outbox |
| `EndDateCalculator` | `endDate = startDate + max(item.durationDays) - 1` | Strategy (can add per-clinic rules) |
| `ReminderPolicy` | `scheduledAt = endDate - clinic.reminderDaysBefore` at `reminderSendHour`, shifted out of quiet hours; never in the past | Strategy |
| `OutboxPublisher` | Polls `outbox_event` every 2 s, publishes to RabbitMQ, marks published | Outbox relay |
| `NotificationConsumer` | Builds message from template, calls sender, updates status, retries | Consumer + retry/DLQ |
| `MessageChannelSender` | `send(MessageRequest)`; implementations per provider, chosen by config | Strategy + Adapter |
| `WhatsAppWebhookController` | Receives `sent/delivered/read/failed` statuses and patient replies | Webhook |
| `ReminderScheduler` | Every minute, picks due reminders with `FOR UPDATE SKIP LOCKED`, queues them | Polling scheduler + ShedLock |
| `MonthlyReportJob` | 1st of month 06:00, aggregates last month per doctor, stores snapshot, sends PDF | Batch job |
| `AuditAspect` | `@Audited` on service methods writes to `audit_log` asynchronously | AOP |

### Base entity and tenant filter

```java
@MappedSuperclass
@Getter @Setter
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @CreatedDate   private Instant createdAt;
    @LastModifiedDate private Instant updatedAt;
    @CreatedBy     private UUID createdBy;
    @Version       private Integer version;
}

@MappedSuperclass
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "clinicId", type = UUID.class))
@Filter(name = "tenantFilter", condition = "clinic_id = :clinicId")
@Getter @Setter
public abstract class TenantAwareEntity extends BaseEntity {
    @Column(name = "clinic_id", nullable = false, updatable = false)
    private UUID clinicId;

    @PrePersist
    void assignTenant() {
        if (clinicId == null) clinicId = TenantContext.requireClinicId();
    }
}
```

### Entities (abridged)

```java
@Entity @Table(name = "visit")
@Getter @Setter
public class Visit extends TenantAwareEntity {
    @ManyToOne(fetch = FetchType.LAZY) private Patient patient;
    @ManyToOne(fetch = FetchType.LAZY) private Doctor doctor;

    @Enumerated(EnumType.STRING) private VisitType visitType;
    private Instant visitDate;
    private String chiefComplaint;
    private String symptoms;

    @JdbcTypeCode(SqlTypes.JSON)
    private Vitals vitals;                    // record Vitals(String bp, Integer pulse, BigDecimal tempF, ...)

    @Convert(converter = EncryptedStringConverter.class)
    private String clinicalNotes;

    private LocalDate followUpDate;
    @Enumerated(EnumType.STRING) private VisitStatus status;

    @OneToMany(mappedBy = "visit", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<VisitDiagnosis> diagnoses = new ArrayList<>();

    @OneToOne(mappedBy = "visit", cascade = CascadeType.ALL)
    private Prescription prescription;
}

@Entity @Table(name = "prescription")
@Getter @Setter
public class Prescription extends TenantAwareEntity {
    @OneToOne(fetch = FetchType.LAZY) @JoinColumn(name = "visit_id") private Visit visit;
    @ManyToOne(fetch = FetchType.LAZY) private Patient patient;
    @ManyToOne(fetch = FetchType.LAZY) private Doctor doctor;
    private LocalDate startDate;
    private LocalDate endDate;
    private String pdfUrl;
    @Enumerated(EnumType.STRING) private PrescriptionStatus status;

    @OneToMany(mappedBy = "prescription", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PrescriptionItem> items = new ArrayList<>();
}

@Entity @Table(name = "reminder")
@Getter @Setter
public class Reminder extends TenantAwareEntity {
    private UUID patientId;
    private UUID prescriptionId;
    private UUID visitId;
    @Enumerated(EnumType.STRING) private ReminderType type;
    private Instant scheduledAt;
    @Enumerated(EnumType.STRING) private ReminderStatus status;
    private int attempts;
    private Instant sentAt;
    private String cancelReason;
}
```

### Visit completion (one transaction, then async)

```java
@Service
@RequiredArgsConstructor
public class VisitService {
    private final VisitRepository visitRepository;
    private final PatientService patientService;
    private final EndDateCalculator endDateCalculator;
    private final OutboxService outboxService;
    private final VisitMapper mapper;

    @Transactional
    @Audited(action = AuditAction.CREATE, entity = "VISIT")
    public VisitResponse completeVisit(CreateVisitRequest req) {
        Patient patient = patientService.getOrRegister(req.patient());   // find by phone + name or create
        Doctor doctor = currentDoctor();

        Visit visit = mapper.toEntity(req);
        visit.setPatient(patient);
        visit.setDoctor(doctor);
        visit.setStatus(VisitStatus.COMPLETED);

        if (req.prescription() != null && !req.prescription().items().isEmpty()) {
            Prescription rx = mapper.toPrescription(req.prescription());
            rx.setVisit(visit);
            rx.setPatient(patient);
            rx.setDoctor(doctor);
            rx.setStartDate(LocalDate.now(ZoneId.of("Asia/Kolkata")));
            rx.setEndDate(endDateCalculator.calculate(rx));
            rx.setStatus(PrescriptionStatus.ACTIVE);
            visit.setPrescription(rx);
        }
        visitRepository.save(visit);

        // same DB transaction: the event can never be lost or sent for a rolled-back visit
        outboxService.record("VISIT", visit.getId(), EventType.VISIT_COMPLETED,
                new VisitCompletedEvent(visit.getId(), visit.getClinicId(), patient.getId(),
                        visit.getPrescription() != null ? visit.getPrescription().getId() : null));
        return mapper.toResponse(visit);
    }
}
```

### Event handling after commit

```java
@Component
@RequiredArgsConstructor
public class VisitCompletedHandler {
    private final PrescriptionPdfService pdfService;
    private final NotificationService notificationService;
    private final ReminderService reminderService;

    @RabbitListener(queues = "visit.completed")
    public void handle(VisitCompletedEvent e) {
        TenantContext.run(e.clinicId(), () -> {
            String pdfUrl = e.prescriptionId() != null ? pdfService.generateAndStore(e.prescriptionId()) : null;
            notificationService.sendVisitSummary(e.visitId(), pdfUrl);   // idempotent by key
            if (e.prescriptionId() != null) reminderService.scheduleFollowUp(e.prescriptionId());
        });
    }
}
```

### Reminder creation

```java
@Service
@RequiredArgsConstructor
public class ReminderService {
    private final ReminderRepository repo;
    private final PrescriptionRepository prescriptionRepo;
    private final ClinicSettingService settings;
    private final ReminderPolicy policy;

    @Transactional
    public void scheduleFollowUp(UUID prescriptionId) {
        Prescription rx = prescriptionRepo.findById(prescriptionId).orElseThrow();
        ClinicSetting cs = settings.get(rx.getClinicId());
        if (repo.existsByPrescriptionIdAndType(prescriptionId, ReminderType.FOLLOW_UP_VISIT)) return; // idempotent

        LocalDate targetDay = rx.getVisit().getFollowUpDate() != null
                ? rx.getVisit().getFollowUpDate().minusDays(cs.getReminderDaysBefore())
                : rx.getEndDate().minusDays(cs.getReminderDaysBefore());

        Instant scheduledAt = policy.resolve(targetDay, cs);  // applies send hour, quiet hours, "not in past"

        Reminder r = new Reminder();
        r.setPatientId(rx.getPatient().getId());
        r.setPrescriptionId(rx.getId());
        r.setVisitId(rx.getVisit().getId());
        r.setType(ReminderType.FOLLOW_UP_VISIT);
        r.setScheduledAt(scheduledAt);
        r.setStatus(ReminderStatus.PENDING);
        repo.save(r);
    }

    /** Patient came back early, or the doctor cancelled the prescription. */
    @Transactional
    public void cancelForPrescription(UUID prescriptionId, String reason) {
        repo.cancelPending(prescriptionId, reason);
    }
}
```

### Channel abstraction

```java
public interface MessageChannelSender {
    Channel channel();                                  // WHATSAPP, SMS, EMAIL
    SendResult send(OutboundMessage msg);               // providerMessageId or error
}

public record OutboundMessage(String toPhone, String templateName, String language,
                              List<String> bodyParams, String documentUrl, String documentFileName) {}
```

Swapping Meta Cloud API for Gupshup or adding SMS fallback is then a new `@Component` plus a config flag, with no change to business code.

## REST API design

Base path `/api/v1`. JWT in `Authorization: Bearer`; `clinicId` comes from the token, never from the URL, so a doctor cannot pass another clinic's id. Responses use a common envelope `{ success, data, error: { code, message }, timestamp }`; lists are paginated with `page`, `size`, `sort`.

| Method | Endpoint | Role | Purpose |
| --- | --- | --- | --- |
| POST | `/auth/login/doctor`, `/auth/login/receptionist` | Public | Email + password → access + refresh token; only for this role |
| POST | `/auth/login/clinic-admin`, `/auth/login/super-admin` | Public | Email + password → challenge for the second step; only for this role |
| POST | `/auth/login/verify` | Public | Challenge + code from the app → access + refresh token |
| POST | `/auth/refresh` | Public | New access token |
| POST | `/auth/forgot-password`, `/auth/reset-password` | Public | OTP / email reset |
| POST | `/admin/clinics` | SUPER\_ADMIN | Onboard clinic + first clinic admin |
| GET / PUT | `/clinic/settings` | CLINIC\_ADMIN | Reminder days, send hour, language, WhatsApp on/off |
| POST / GET | `/clinic/users` | CLINIC\_ADMIN | Add doctors and receptionists |
| GET | `/patients/search?phone=&name=` | DOCTOR, RECEPTIONIST | Find patient (shows family members on same phone); all patients of the clinic without parameters |
| POST | `/patients` | DOCTOR, RECEPTIONIST | Register patient + consent flag |
| GET | `/patients/{id}` | DOCTOR | Profile, allergies, chronic notes |
| GET | `/patients/{id}/visits` | DOCTOR | Visit history in this clinic |
| POST | `/visits` | DOCTOR | Create visit with diagnosis + prescription (main flow) |
| PUT | `/visits/{id}` | DOCTOR | Edit within 24 h; re-sends corrected prescription |
| GET | `/visits/{id}` | DOCTOR | Visit detail |
| GET | `/prescriptions/{id}/pdf` | DOCTOR | Pre-signed PDF URL |
| POST | `/prescriptions/{id}/resend` | DOCTOR, RECEPTIONIST | Re-send on WhatsApp |
| GET | `/medicines/search?q=` | DOCTOR | Autocomplete (Redis cached) |
| GET | `/diseases/search?q=` | DOCTOR | ICD-10 autocomplete |
| GET | `/reminders?status=&from=&to=` | DOCTOR, RECEPTIONIST | Upcoming and sent reminders |
| PATCH | `/reminders/{id}` | DOCTOR | Reschedule or cancel |
| GET | `/notifications?status=FAILED` | CLINIC\_ADMIN | Delivery log, failed messages |
| GET | `/reports/doctor/monthly?month=2026-11` | DOCTOR | Monthly report JSON for dashboard |
| GET | `/reports/doctor/monthly/export?month=2026-11&format=pdf` | DOCTOR | PDF / XLSX download |
| GET | `/reports/clinic/summary?from=&to=` | CLINIC\_ADMIN | Clinic-wide stats |
| GET / POST | `/webhooks/whatsapp` | Public, signature-verified | Meta verification + status and reply callbacks |

**Sample: create visit**

```json
POST /api/v1/visits
{
  "patient": { "id": null, "phone": "+919876543210", "fullName": "Ravi Kumar", "gender": "MALE", "dateOfBirth": "1988-04-12", "whatsappConsent": true },
  "visitType": "NEW",
  "chiefComplaint": "Fever and body ache for 3 days",
  "vitals": { "bp": "128/84", "pulse": 92, "tempF": 101.2, "weightKg": 74, "spo2": 97 },
  "diagnoses": [ { "diseaseId": 1021, "primary": true }, { "freeText": "Suspected dengue - test advised" } ],
  "advice": "Plenty of fluids. CBC + NS1 test.",
  "followUpDate": null,
  "prescription": {
    "items": [
      { "medicineId": 501, "dosage": "1 tablet", "frequency": "1-1-1", "timing": "AFTER_FOOD", "durationDays": 5 },
      { "medicineId": 877, "dosage": "1 tablet", "frequency": "1-0-1", "timing": "AFTER_FOOD", "durationDays": 20 }
    ]
  }
}

201 Created
{ "success": true, "data": { "visitId": "6f1c...", "prescriptionId": "a93e...", "endDate": "2027-01-03",
  "reminderScheduledFor": "2027-01-01T10:00:00+05:30", "whatsappStatus": "QUEUED" } }
```

## WhatsApp integration

Business-initiated WhatsApp messages (prescription shared, reminders, reports) must use **pre-approved templates**; free-form text is allowed only within 24 hours of the patient's last message. Design every outgoing message as a template from day one.

**Provider options**

| Option | Pros | Cons |
| --- | --- | --- |
| Meta WhatsApp Cloud API (direct) | No middleman markup, official, full webhook control | You handle Business verification, number setup and template approval yourself |
| BSP (Gupshup, Interakt, AiSensy, Twilio) | Faster onboarding, dashboard, support, sometimes SMS fallback in one place | Per-message markup, vendor lock-in |

Use one platform-owned number for v1 ("MedConnect on behalf of Dr. X"); offer "clinic's own number" as a premium plan feature later. Check current per-conversation pricing for India (utility category) on Meta's pricing page before setting your plan prices.

**Templates to register (utility category)**

| Code | Example body (params in braces) | Attachment |
| --- | --- | --- |
| `PRESCRIPTION_SHARED` | Hello {1}, your prescription from Dr. {2} at {3} dated {4} is attached. Diagnosis: {5}. Course ends on {6}. | PDF document header |
| `FOLLOW_UP_REMINDER` | Hello {1}, your medicine course from Dr. {2} ends on {3}. Please visit {4} for a follow-up. Reply 1 to confirm, 2 to reschedule. | Quick-reply buttons |
| `MEDICINE_DOSE_REMINDER` (optional) | {1}, time for your {2} ({3}). | — |
| `REPORT_READY` (to doctor) | Dr. {1}, your report for {2} is ready: {3} patients, {4} visits. | PDF |

Keep Hindi copies of every template (`language = hi`) and pick by `clinic_setting.default_language` or patient preference.

**Sending flow**

1. `NotificationService` creates a `notification` row with `status = PENDING` and `idempotency_key = PRESCRIPTION:<id>:WHATSAPP`. The unique key stops duplicates if the event is processed twice.
2. Consent check: if the patient has no `WHATSAPP` consent with `granted = true`, mark `SKIPPED` and fall back to SMS if enabled.
3. Message goes to RabbitMQ queue `notification.whatsapp`.
4. `NotificationConsumer` uploads the PDF (or passes a short-lived pre-signed S3 link) and calls `POST https://graph.facebook.com/<version>/<phone_number_id>/messages`.
5. Store returned `wamid` in `provider_message_id`, set `SENT`.
6. Webhook updates `DELIVERED`, `READ` or `FAILED` by `wamid`.
7. Failures: retry 3 times with exponential backoff (1 min, 5 min, 30 min) via a RabbitMQ delay/retry queue; then dead-letter queue + `FAILED` + visible in the clinic admin's failed-messages list with a "Resend" button.

**Webhook handling**

- Verify `X-Hub-Signature-256` with the app secret before touching the payload.
- Return 200 fast; push the payload to a queue and process async.
- Patient replies: "1" → mark reminder `CONFIRMED` and notify the receptionist; "2" → create a reschedule request; "STOP" → write `patient_consent` with `granted = false` and stop all WhatsApp messages to that number.
- Rate-limit per WhatsApp number tier using a Redis token bucket so you never exceed Meta's messaging limits.

## Reminder scheduler design

Reminders are stored as rows with `scheduled_at`, and a poller sends the due ones; this survives restarts, scales across instances and lets doctors reschedule or cancel, which in-memory timers or a `@Scheduled` per reminder cannot.

**When is the reminder sent?**

- Prescription end date = start date + longest `duration_days` - 1. A 20-day course starting 1 Dec ends 20 Dec.
- Reminder day = end date - `reminder_days_before` (default 2) = 18 Dec, as you described.
- If the doctor sets an explicit `follow_up_date`, that wins: reminder = follow-up date - N days.
- Send time = clinic's `reminder_send_hour` (default 10:00 IST), moved out of quiet hours, and never in the past (a 2-day course gets a reminder "tomorrow 10 AM" or is skipped, as per clinic setting).
- Optional second nudge on the end date itself if the first was not read.

**Lifecycle**

`PENDING` → `QUEUED` → `SENT` (→ `CONFIRMED` if patient replies 1) or `FAILED` after retries; `PENDING` → `CANCELLED` if the patient visits again before the reminder (new visit for same patient + doctor cancels pending follow-ups), or the prescription is cancelled or superseded.

**Poller**

```java
@Component
@RequiredArgsConstructor
public class ReminderScheduler {
    private final ReminderRepository repo;
    private final RabbitTemplate rabbit;

    @Scheduled(cron = "0 * * * * *")                       // every minute
    @SchedulerLock(name = "reminderDispatch", lockAtMostFor = "50s")
    @Transactional
    public void dispatchDue() {
        List<Reminder> due = repo.lockDueBatch(Instant.now(), 500);
        for (Reminder r : due) {
            r.setStatus(ReminderStatus.QUEUED);
            rabbit.convertAndSend("reminder.exchange", "reminder.due",
                    new ReminderDueEvent(r.getId(), r.getClinicId()));
        }
    }
}

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {
    @Query(value = """
        SELECT * FROM reminder
        WHERE status = 'PENDING' AND scheduled_at <= :now
        ORDER BY scheduled_at
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<Reminder> lockDueBatch(Instant now, int limit);
}
```

`FOR UPDATE SKIP LOCKED` lets several instances poll safely without sending one reminder twice; ShedLock is an extra guard. At larger scale, replace the poller with Quartz (clustered JDBC store) or a delayed-message queue, keeping the `reminder` table as the source of truth.

## Monthly report generation

On the 1st of every month at 06:00 IST, a job computes last month's numbers per doctor per clinic, stores them as a JSON snapshot in `monthly_report`, renders a PDF and Excel file, and sends the PDF to the doctor on WhatsApp and email. The dashboard reads the snapshot for past months and runs live queries only for the current month.

**Report contents**

| Section | Metric |
| --- | --- |
| Summary | Total visits, unique patients, new vs returning patients, follow-up visits, average visits per day, busiest weekday |
| Diseases | Top 10 diagnoses with count and % share; trend vs previous month |
| Medicines | Top 10 prescribed medicines with prescription count; generic vs brand share |
| Demographics | Patients by age band and gender |
| Follow-up effectiveness | Reminders sent, delivered, read, and % of reminded patients who returned within 7 days |
| Messaging | WhatsApp sent / delivered / failed |
| Revenue (if fees are recorded) | Consultation fee total |

**Aggregation queries**

```sql
-- totals
SELECT count(*)                                  AS total_visits,
       count(DISTINCT patient_id)                AS unique_patients,
       count(*) FILTER (WHERE visit_type = 'NEW')       AS new_visits,
       count(*) FILTER (WHERE visit_type = 'FOLLOW_UP') AS follow_up_visits
FROM visit
WHERE clinic_id = :clinicId AND doctor_id = :doctorId
  AND visit_date >= :monthStart AND visit_date < :nextMonthStart
  AND status = 'COMPLETED';

-- top diagnoses
SELECT coalesce(d.name, vd.free_text) AS diagnosis, count(*) AS cases
FROM visit v
JOIN visit_diagnosis vd ON vd.visit_id = v.id
LEFT JOIN disease_master d ON d.id = vd.disease_id
WHERE v.clinic_id = :clinicId AND v.doctor_id = :doctorId
  AND v.visit_date >= :monthStart AND v.visit_date < :nextMonthStart
GROUP BY 1 ORDER BY cases DESC LIMIT 10;

-- top medicines
SELECT pi.medicine_name, count(*) AS times_prescribed
FROM prescription p
JOIN prescription_item pi ON pi.prescription_id = p.id
WHERE p.clinic_id = :clinicId AND p.doctor_id = :doctorId
  AND p.start_date >= :monthStart AND p.start_date < :nextMonthStart
GROUP BY 1 ORDER BY times_prescribed DESC LIMIT 10;

-- reminder effectiveness: reminded patients who came back within 7 days of the reminder
SELECT count(*) AS reminded,
       count(*) FILTER (WHERE EXISTS (
           SELECT 1 FROM visit v2
           WHERE v2.patient_id = r.patient_id AND v2.clinic_id = r.clinic_id
             AND v2.visit_date BETWEEN r.sent_at AND r.sent_at + interval '7 days')) AS returned
FROM reminder r
WHERE r.clinic_id = :clinicId AND r.status IN ('SENT','CONFIRMED')
  AND r.sent_at >= :monthStart AND r.sent_at < :nextMonthStart;
```

**Job design**

- `MonthlyReportJob` (`@Scheduled(cron = "0 0 6 1 * *", zone = "Asia/Kolkata")` + ShedLock) publishes one `GenerateReportCommand` per (clinic, doctor) to a queue, so 2,000 doctors are processed in parallel by workers instead of one long loop.
- The unique key `(clinic_id, doctor_id, report_month)` makes regeneration an upsert; a doctor can click "Regenerate" if late edits happened.
- Run report queries on a PostgreSQL read replica so they never slow down the doctor's live screens.
- PDF via Thymeleaf HTML template → Flying Saucer, with charts rendered server-side (JFreeChart or XChart) as PNG.

## Security, privacy and compliance

Patient health data is sensitive personal data, so privacy has to be in the design, not added later. Get a lawyer to confirm obligations before launch; the points below are engineering guidance, not legal advice.

- **India's DPDP Act, 2023 and its Rules:** record explicit patient consent (stored in `patient_consent` with source and timestamp), use data only for the stated purpose, support access, correction and erasure requests, and report breaches. The clinic is typically the data fiduciary and your platform the data processor, so sign a data processing agreement with each clinic.
- **Telemedicine Practice Guidelines / prescription rules:** prescription PDF must show doctor's name, qualification, registration number, clinic address, date and signature.
- **ABDM (Ayushman Bharat Digital Mission):** optional later integration for ABHA ids and sharing records; keep `abha_id` ready in the schema.
- **Authentication:** BCrypt passwords, JWT with short expiry, refresh-token rotation stored hashed, login rate limiting, optional 2FA (OTP) for doctors and admins.
- **Authorisation:** role checks with `@PreAuthorize`, tenant filter on every query, ownership checks (a doctor sees only visits for their clinic; optionally only their own patients).
- **Encryption:** TLS 1.2+ everywhere; RDS/disk encryption at rest; field-level AES-GCM for clinical notes; S3 server-side encryption; prescription PDF links are pre-signed and expire in 15 minutes to 24 hours.
- **Minimal data in WhatsApp:** template text should not carry detailed diagnosis by default; make "include diagnosis in message" a clinic setting, since phones are shared in families.
- **Audit:** every view, export and change of patient data is logged with user, time and IP; logs retained per clinic contract.
- **Secrets:** WhatsApp tokens, DB passwords and encryption keys in AWS Secrets Manager / Vault, never in `application.yml`.
- **Backups:** daily snapshots + point-in-time recovery; quarterly restore drill.
- **Application security:** OWASP Top 10 checks, dependency scanning (OWASP Dependency-Check / Snyk), input validation, no PHI in logs (mask phone as `+91******3210`).

## Deployment and scaling

| Stage | Setup | Handles roughly |
| --- | --- | --- |
| MVP | 1 VM or AWS Lightsail / EC2: Docker Compose with app, PostgreSQL, Redis, RabbitMQ; S3 for files | First 20–50 clinics |
| Growth | AWS ECS or EKS with 2–4 app instances behind an ALB; RDS PostgreSQL Multi-AZ + read replica; ElastiCache Redis; Amazon MQ (RabbitMQ) | Hundreds of clinics |
| Scale | Split `notification` and `report` into separate services; Kafka for events; partitioned tables; CDN for frontend | Thousands of clinics |

- Region: AWS Mumbai (`ap-south-1`) so health data stays in India.
- CI/CD: GitHub Actions → build, unit + Testcontainers integration tests → Docker image → deploy with rolling update; Flyway runs migrations on start.
- Environments: dev, staging (WhatsApp test number), prod.
- Monitoring alerts: WhatsApp failure rate > 5%, reminder backlog (PENDING with `scheduled_at` older than 10 min), queue depth, p95 latency, DB connections.
- Stateless app instances (JWT, no HTTP session) so you can add instances freely; schedulers coordinate through ShedLock and `SKIP LOCKED`.

**Testing strategy:** JUnit 5 + Mockito for services (end-date and reminder-date rules need many edge-case tests: 1-day courses, month ends, quiet hours, follow-up date overrides); Testcontainers for PostgreSQL and RabbitMQ; WireMock to stub the WhatsApp API; contract tests for the frontend APIs.

## Additional feature ideas

| Feature | What it does | Value | Effort |
| --- | --- | --- | --- |
| Appointment booking | Patient books a slot via WhatsApp reply or a web link; receptionist queue view; token number | Fills the doctor's schedule, fewer no-shows | Medium |
| WhatsApp chatbot | Patient types "prescription" to get the latest PDF, "book" to book, "history" for past visits | Big patient convenience, cuts reception calls | Medium |
| Medicine dose reminders | Daily WhatsApp nudges per `1-0-1` schedule (patient opts in) | Better adherence; strong selling point | Low–Medium |
| Prescription templates | Doctor saves common prescriptions ("Viral fever adult") and applies in one click | Saves doctor time on every visit | Low |
| Voice-to-text / AI notes | Doctor dictates; speech-to-text + LLM fills symptoms, diagnosis and medicines for review | Very fast data entry | High |
| Drug interaction and allergy alerts | Warns when a prescribed medicine clashes with another or with recorded allergies | Patient safety | Medium (needs a drug database) |
| Lab test orders and reports | Doctor orders tests; lab or patient uploads report; shown in patient timeline and sent on WhatsApp | Complete patient record | Medium |
| Billing and invoices | Consultation and procedure fees, GST invoice, UPI payment link on WhatsApp | Revenue for clinics, upsell for you | Medium |
| Pharmacy integration | Send prescription to a partner pharmacy for home delivery | Patient convenience, commission revenue | High |
| Patient app / portal | OTP login to see all prescriptions across clinics, download PDFs, book visits | Retention | Medium |
| Multi-language | Hindi and regional-language templates and PDFs | Reach in Tier 2/3 towns | Low |
| Vaccination and chronic-care tracking | Schedules for children's vaccines, diabetes/BP periodic checks with recurring reminders | Recurring visits for clinics | Medium |
| Analytics for clinic owners | Revenue trends, doctor-wise load, disease seasonality (dengue spikes), patient retention cohort | Business insight | Medium |
| Feedback and reviews | WhatsApp rating after visit; push happy patients to Google review link | Clinic growth | Low |
| Teleconsultation | Video call (Jitsi / Agora) + e-prescription | New revenue line | High |
| ABDM / ABHA integration | Link ABHA id, push health records to the national network | Compliance edge, government programmes | High |
| Offline mode | PWA caches today's patients and syncs when internet returns | Works in small towns with weak internet | Medium |
| SaaS billing | Plans by doctors and message volume, Razorpay subscriptions, usage meter | How you make money | Medium |

**Recommended order after v1:** prescription templates, appointment booking, WhatsApp chatbot, billing with UPI links, then dose reminders and lab reports.

## Build phases

1. **Foundation (2 weeks):** Spring Boot project, Flyway, base entities, tenant context, auth with JWT and roles, clinic and user management, Swagger, Docker Compose.
2. **Patients and visits (2 weeks):** patient registry with phone search and family members, consent, visit form with vitals, diagnosis, medicine and disease masters with autocomplete.
3. **Prescriptions and PDF (1 week):** prescription items, end-date calculation, PDF with doctor details and signature, S3 storage.
4. **WhatsApp delivery (2 weeks):** Meta Business setup and template approval (start this in phase 1, approval takes time), outbox, RabbitMQ, sender, webhooks, retries, failed-messages screen.
5. **Reminders (1 week):** reminder rules, poller with `SKIP LOCKED`, cancel on revisit, patient reply handling.
6. **Reports (1–2 weeks):** dashboard APIs, monthly job, PDF and Excel export, WhatsApp/email delivery.
7. **Hardening (1–2 weeks):** audit logging, field encryption, rate limits, monitoring and alerts, load test, backup drill, pilot with 2–3 clinics.

About 10–12 weeks for one experienced full-stack developer, including the React doctor portal.
