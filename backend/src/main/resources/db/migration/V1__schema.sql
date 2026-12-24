-- Every BaseEntity table carries created_at, updated_at, created_by and version.

CREATE TABLE clinic (
    id               UUID PRIMARY KEY,
    name             VARCHAR(200) NOT NULL,
    type             VARCHAR(20)  NOT NULL,                  -- HOSPITAL | CLINIC
    registration_no  VARCHAR(100),
    phone            VARCHAR(16),
    email            VARCHAR(150),
    address_line     VARCHAR(300),
    city             VARCHAR(100),
    state            VARCHAR(100),
    pincode          VARCHAR(10),
    timezone         VARCHAR(50)  NOT NULL DEFAULT 'Asia/Kolkata',
    status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | SUSPENDED
    last_mrn         INT          NOT NULL DEFAULT 0,        -- counter behind clinic_patient.clinic_mrn
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       UUID,
    version          INT          NOT NULL DEFAULT 0
);

CREATE TABLE clinic_setting (
    clinic_id                 UUID PRIMARY KEY REFERENCES clinic(id),
    reminder_days_before      INT     NOT NULL DEFAULT 2  CHECK (reminder_days_before BETWEEN 0 AND 30),
    reminder_send_hour        INT     NOT NULL DEFAULT 10 CHECK (reminder_send_hour BETWEEN 0 AND 23),
    quiet_hours_start         INT     NOT NULL DEFAULT 20 CHECK (quiet_hours_start BETWEEN 0 AND 23),
    quiet_hours_end           INT     NOT NULL DEFAULT 9  CHECK (quiet_hours_end BETWEEN 0 AND 23),
    skip_past_reminders       BOOLEAN NOT NULL DEFAULT FALSE, -- short course: FALSE = next day, TRUE = skip
    whatsapp_enabled          BOOLEAN NOT NULL DEFAULT TRUE,
    sms_fallback_enabled      BOOLEAN NOT NULL DEFAULT FALSE,
    include_diagnosis         BOOLEAN NOT NULL DEFAULT FALSE, -- phones are shared in families
    whatsapp_phone_number_id  VARCHAR(50),
    default_language          VARCHAR(10) NOT NULL DEFAULT 'en',
    version                   INT     NOT NULL DEFAULT 0
);

CREATE TABLE subscription (
    id           UUID PRIMARY KEY,
    clinic_id    UUID NOT NULL UNIQUE REFERENCES clinic(id),
    plan         VARCHAR(30) NOT NULL,                       -- TRIAL | BASIC | PREMIUM
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    starts_on    DATE NOT NULL,
    ends_on      DATE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by   UUID,
    version      INT NOT NULL DEFAULT 0
);

CREATE TABLE app_user (
    id             UUID PRIMARY KEY,
    clinic_id      UUID REFERENCES clinic(id),               -- NULL for SUPER_ADMIN
    full_name      VARCHAR(150) NOT NULL,
    email          VARCHAR(150) NOT NULL,                    -- always stored lower case
    phone          VARCHAR(16),
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(30)  NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE | DISABLED
    last_login_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by     UUID,
    version        INT          NOT NULL DEFAULT 0,
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CHECK (role = 'SUPER_ADMIN' OR clinic_id IS NOT NULL)
);
CREATE INDEX idx_app_user_clinic ON app_user(clinic_id);

CREATE TABLE refresh_token (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES app_user(id),
    family_id    UUID NOT NULL,                              -- all rotations of one login
    token_hash   VARCHAR(64) NOT NULL UNIQUE,                -- SHA-256, never the token itself
    expires_at   TIMESTAMPTZ NOT NULL,
    revoked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_token_user   ON refresh_token(user_id);
CREATE INDEX idx_refresh_token_family ON refresh_token(family_id);

CREATE TABLE doctor (
    id                 UUID PRIMARY KEY,
    user_id            UUID NOT NULL UNIQUE REFERENCES app_user(id),
    specialization     VARCHAR(100),
    qualification      VARCHAR(200),
    registration_no    VARCHAR(50) NOT NULL,
    signature_key      VARCHAR(500),
    consultation_fee   NUMERIC(10,2),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by         UUID,
    version            INT NOT NULL DEFAULT 0
);

CREATE TABLE doctor_clinic (
    doctor_id  UUID NOT NULL REFERENCES doctor(id),
    clinic_id  UUID NOT NULL REFERENCES clinic(id),
    PRIMARY KEY (doctor_id, clinic_id)
);

CREATE TABLE patient (
    id             UUID PRIMARY KEY,
    phone          VARCHAR(16)  NOT NULL,                    -- E.164; NOT unique, families share phones
    full_name      VARCHAR(150) NOT NULL,
    gender         VARCHAR(10),
    date_of_birth  DATE,
    blood_group    VARCHAR(5),
    abha_id        VARCHAR(20),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by     UUID,
    version        INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_patient_phone ON patient(phone);

CREATE TABLE clinic_patient (
    id               UUID PRIMARY KEY,
    clinic_id        UUID NOT NULL REFERENCES clinic(id),
    patient_id       UUID NOT NULL REFERENCES patient(id),
    clinic_mrn       VARCHAR(30) NOT NULL,
    allergies        TEXT,                                   -- encrypted
    chronic_notes    TEXT,                                   -- encrypted
    first_visit_at   TIMESTAMPTZ,
    last_visit_at    TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by       UUID,
    version          INT NOT NULL DEFAULT 0,
    UNIQUE (clinic_id, patient_id),
    UNIQUE (clinic_id, clinic_mrn)
);
CREATE INDEX idx_clinic_patient_patient ON clinic_patient(patient_id);

-- append-only: the newest row per patient + clinic + channel is the current state
CREATE TABLE patient_consent (
    id            UUID PRIMARY KEY,
    patient_id    UUID NOT NULL REFERENCES patient(id),
    clinic_id     UUID NOT NULL REFERENCES clinic(id),
    channel       VARCHAR(20) NOT NULL,
    granted       BOOLEAN NOT NULL,
    source        VARCHAR(30) NOT NULL,
    recorded_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    recorded_by   UUID
);
CREATE INDEX idx_consent_current ON patient_consent(patient_id, clinic_id, channel, recorded_at DESC);

CREATE TABLE disease_master (
    id         BIGSERIAL PRIMARY KEY,
    icd10_code VARCHAR(10) UNIQUE,
    name       VARCHAR(200) NOT NULL,
    category   VARCHAR(100)
);
CREATE INDEX idx_disease_name ON disease_master USING gin (to_tsvector('simple', name || ' ' || coalesce(icd10_code, '')));

CREATE TABLE medicine_master (
    id              BIGSERIAL PRIMARY KEY,
    clinic_id       UUID REFERENCES clinic(id),              -- NULL = global list
    brand_name      VARCHAR(200) NOT NULL,
    generic_name    VARCHAR(200),
    form            VARCHAR(30),
    strength        VARCHAR(50),
    manufacturer    VARCHAR(150)
);
CREATE INDEX idx_medicine_name ON medicine_master USING gin (to_tsvector('simple', brand_name || ' ' || coalesce(generic_name, '')));

CREATE TABLE visit (
    id                UUID PRIMARY KEY,
    clinic_id         UUID NOT NULL REFERENCES clinic(id),
    patient_id        UUID NOT NULL REFERENCES patient(id),
    doctor_id         UUID NOT NULL REFERENCES doctor(id),
    visit_type        VARCHAR(20) NOT NULL,
    visit_date        TIMESTAMPTZ NOT NULL,
    chief_complaint   TEXT,
    symptoms          TEXT,
    vitals            JSONB,
    clinical_notes    TEXT,                                  -- encrypted
    advice            TEXT,
    follow_up_date    DATE,
    consultation_fee  NUMERIC(10,2),                         -- snapshot of the doctor's fee
    status            VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    parent_visit_id   UUID REFERENCES visit(id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by        UUID REFERENCES app_user(id),
    version           INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_visit_doctor_date  ON visit(clinic_id, doctor_id, visit_date);
CREATE INDEX idx_visit_patient      ON visit(clinic_id, patient_id, visit_date DESC);

CREATE TABLE visit_diagnosis (
    id            BIGSERIAL PRIMARY KEY,
    visit_id      UUID NOT NULL REFERENCES visit(id),
    disease_id    BIGINT REFERENCES disease_master(id),
    free_text     VARCHAR(300),
    is_primary    BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (disease_id IS NOT NULL OR free_text IS NOT NULL)
);
CREATE INDEX idx_diag_visit ON visit_diagnosis(visit_id);

CREATE TABLE prescription (
    id               UUID PRIMARY KEY,
    clinic_id        UUID NOT NULL REFERENCES clinic(id),
    visit_id         UUID NOT NULL REFERENCES visit(id),
    patient_id       UUID NOT NULL REFERENCES patient(id),
    doctor_id        UUID NOT NULL REFERENCES doctor(id),
    start_date       DATE NOT NULL,
    end_date         DATE NOT NULL,
    pdf_key          VARCHAR(500),                           -- object key; links are pre-signed on demand
    revised          BOOLEAN NOT NULL DEFAULT FALSE,
    status           VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by       UUID,
    version          INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_prescription_visit ON prescription(visit_id);
-- an edited prescription is kept as SUPERSEDED, so a visit has many rows but one current one
CREATE UNIQUE INDEX uq_prescription_current ON prescription(visit_id) WHERE status IN ('ACTIVE', 'COMPLETED');

CREATE TABLE prescription_item (
    id               BIGSERIAL PRIMARY KEY,
    prescription_id  UUID NOT NULL REFERENCES prescription(id),
    medicine_id      BIGINT REFERENCES medicine_master(id),
    medicine_name    VARCHAR(300) NOT NULL,                  -- snapshot
    dosage           VARCHAR(50),
    frequency        VARCHAR(20) NOT NULL,
    timing           VARCHAR(30),
    duration_days    INT NOT NULL CHECK (duration_days > 0),
    quantity         INT,
    instructions     VARCHAR(300)
);
CREATE INDEX idx_item_prescription ON prescription_item(prescription_id);
CREATE INDEX idx_item_medicine ON prescription_item(medicine_id);

CREATE TABLE reminder (
    id                UUID PRIMARY KEY,
    clinic_id         UUID NOT NULL REFERENCES clinic(id),
    patient_id        UUID NOT NULL REFERENCES patient(id),
    doctor_id         UUID NOT NULL REFERENCES doctor(id),
    prescription_id   UUID REFERENCES prescription(id),
    visit_id          UUID NOT NULL REFERENCES visit(id),
    type              VARCHAR(30) NOT NULL,
    due_date          DATE NOT NULL,                         -- course end or follow-up date named in the message
    scheduled_at      TIMESTAMPTZ NOT NULL,
    status            VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    sent_at           TIMESTAMPTZ,
    cancel_reason     VARCHAR(100),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by        UUID,
    version           INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_reminder_due ON reminder(scheduled_at) WHERE status = 'PENDING';
CREATE INDEX idx_reminder_clinic ON reminder(clinic_id, scheduled_at);
CREATE INDEX idx_reminder_patient ON reminder(patient_id);
CREATE UNIQUE INDEX uq_reminder_open ON reminder(visit_id, type) WHERE status IN ('PENDING', 'QUEUED');

CREATE TABLE message_template (
    id                 BIGSERIAL PRIMARY KEY,
    code               VARCHAR(50) NOT NULL,
    language           VARCHAR(10) NOT NULL,
    provider_template  VARCHAR(100) NOT NULL,                -- name approved in Meta Business Manager
    subject            VARCHAR(200) NOT NULL,                -- email only
    body               TEXT NOT NULL,                        -- used as-is for SMS and email
    param_count        INT NOT NULL,
    UNIQUE (code, language)
);

CREATE TABLE notification (
    id                   UUID PRIMARY KEY,
    clinic_id            UUID NOT NULL REFERENCES clinic(id),
    patient_id           UUID REFERENCES patient(id),
    visit_id             UUID REFERENCES visit(id),
    recipient            VARCHAR(150) NOT NULL,              -- phone, or address for EMAIL
    channel              VARCHAR(20) NOT NULL,
    template_code        VARCHAR(50) NOT NULL,
    language             VARCHAR(10) NOT NULL,
    payload              JSONB NOT NULL,
    reference_type       VARCHAR(30) NOT NULL,
    reference_id         UUID NOT NULL,
    status               VARCHAR(20) NOT NULL,               -- PENDING | SENDING | SENT | DELIVERED | READ | FAILED | SKIPPED
    provider_message_id  VARCHAR(200) UNIQUE,
    error_code           VARCHAR(50),
    error_message        VARCHAR(500),
    attempts             INT NOT NULL DEFAULT 0,
    last_attempt_at      TIMESTAMPTZ,
    idempotency_key      VARCHAR(150) NOT NULL UNIQUE,
    sent_at              TIMESTAMPTZ,
    delivered_at         TIMESTAMPTZ,
    read_at              TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by           UUID,
    version              INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_notif_clinic_date ON notification(clinic_id, created_at);
CREATE INDEX idx_notif_visit ON notification(visit_id);
CREATE INDEX idx_notif_sending ON notification(last_attempt_at) WHERE status = 'SENDING';

CREATE TABLE outbox_event (
    id              BIGSERIAL PRIMARY KEY,
    aggregate_type  VARCHAR(50) NOT NULL,
    aggregate_id    UUID NOT NULL,
    routing_key     VARCHAR(100) NOT NULL,
    payload         JSONB NOT NULL,
    published       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_outbox_unpublished ON outbox_event(id) WHERE published = FALSE;

CREATE TABLE monthly_report (
    id              UUID PRIMARY KEY,
    clinic_id       UUID NOT NULL REFERENCES clinic(id),
    doctor_id       UUID NOT NULL REFERENCES doctor(id),
    report_month    DATE NOT NULL,
    summary         JSONB NOT NULL,
    pdf_key         VARCHAR(500),
    excel_key       VARCHAR(500),
    generated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by      UUID,
    version         INT NOT NULL DEFAULT 0,
    UNIQUE (clinic_id, doctor_id, report_month)
);

CREATE TABLE audit_log (
    id           BIGSERIAL PRIMARY KEY,
    clinic_id    UUID,
    user_id      UUID,
    action       VARCHAR(30) NOT NULL,
    entity_type  VARCHAR(50) NOT NULL,
    entity_id    VARCHAR(50),
    ip_address   VARCHAR(45),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_entity ON audit_log(entity_type, entity_id);
CREATE INDEX idx_audit_clinic ON audit_log(clinic_id, created_at);

-- ShedLock
CREATE TABLE shedlock (
    name       VARCHAR(64)  PRIMARY KEY,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
