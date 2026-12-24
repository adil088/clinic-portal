-- Admins sign in with a password and a code from an authenticator app.
ALTER TABLE app_user
    ADD COLUMN totp_secret    TEXT,                          -- encrypted; NULL until it has been set up
    ADD COLUMN totp_last_step BIGINT NOT NULL DEFAULT 0;     -- a code is accepted once

CREATE TABLE recovery_code (
    id         UUID PRIMARY KEY,
    user_id    UUID NOT NULL REFERENCES app_user(id),
    code_hash  VARCHAR(64) NOT NULL,                         -- SHA-256; the row is deleted when the code is used
    UNIQUE (user_id, code_hash)
);

-- sessions renew themselves, so admins who are signed in now would otherwise never be asked
UPDATE refresh_token SET revoked_at = now()
WHERE revoked_at IS NULL AND user_id IN (SELECT id FROM app_user WHERE role IN ('SUPER_ADMIN', 'CLINIC_ADMIN'));
