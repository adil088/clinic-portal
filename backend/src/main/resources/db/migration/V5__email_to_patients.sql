-- Patients get their prescriptions and reminders by email, or on WhatsApp once a clinic is switched over.
ALTER TABLE patient ADD COLUMN email VARCHAR(150);           -- NOT unique, families share addresses

ALTER TABLE clinic_setting RENAME COLUMN whatsapp_enabled TO messages_enabled;
ALTER TABLE clinic_setting ADD COLUMN patient_channel VARCHAR(20) NOT NULL DEFAULT 'EMAIL'
    CHECK (patient_channel IN ('EMAIL', 'WHATSAPP'));

-- Nobody can answer an email with "1", and an email has room for whole sentences. NULL: body is used.
ALTER TABLE message_template ADD COLUMN email_body TEXT;
UPDATE message_template SET email_body = E'Hello {1},\n\nYour prescription from Dr. {2}, dated {4}, is attached. The course ends on {6}.\n\nIf anything is unclear, please ask the clinic.'
WHERE code = 'PRESCRIPTION_SHARED' AND language = 'en';
UPDATE message_template SET email_body = E'Hello {1},\n\nDr. {2} has changed your prescription dated {4}. Please follow the attached copy and throw the earlier one away. The course ends on {6}.\n\nIf anything is unclear, please ask the clinic.'
WHERE code = 'PRESCRIPTION_REVISED' AND language = 'en';
UPDATE message_template SET email_body = E'Hello {1},\n\nYour medicine course from Dr. {2} ends on {3}. Please visit {4} for a follow-up.\n\nIf that day does not suit you, please contact the clinic.'
WHERE code = 'FOLLOW_UP_REMINDER' AND language = 'en';
UPDATE message_template SET email_body = E'Hello {1},\n\nYour follow-up with Dr. {2} at {4} is due on {3}.\n\nIf that day does not suit you, please contact the clinic.'
WHERE code = 'FOLLOW_UP_VISIT' AND language = 'en';
