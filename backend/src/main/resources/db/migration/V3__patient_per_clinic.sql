-- A patient record belongs to one clinic. While it was shared, one clinic could change the phone number to
-- which another clinic sends prescriptions, and could read the birth date the other clinic had recorded.
-- The clinic that registered the patient first keeps the record; every other clinic gets its own copy.
CREATE TEMP TABLE patient_split ON COMMIT DROP AS
SELECT id AS link_id, clinic_id, patient_id AS old_id, gen_random_uuid() AS new_id
FROM (SELECT id, clinic_id, patient_id,
             row_number() OVER (PARTITION BY patient_id ORDER BY created_at, id) AS position
      FROM clinic_patient) links
WHERE position > 1;

INSERT INTO patient (id, phone, full_name, gender, date_of_birth, blood_group, abha_id, created_at, updated_at, created_by)
SELECT s.new_id, p.phone, p.full_name, p.gender, p.date_of_birth, p.blood_group, p.abha_id, p.created_at, now(), p.created_by
FROM patient_split s JOIN patient p ON p.id = s.old_id;

UPDATE clinic_patient t  SET patient_id = s.new_id FROM patient_split s WHERE t.id = s.link_id;
UPDATE patient_consent t SET patient_id = s.new_id FROM patient_split s WHERE t.patient_id = s.old_id AND t.clinic_id = s.clinic_id;
UPDATE visit t           SET patient_id = s.new_id FROM patient_split s WHERE t.patient_id = s.old_id AND t.clinic_id = s.clinic_id;
UPDATE prescription t    SET patient_id = s.new_id FROM patient_split s WHERE t.patient_id = s.old_id AND t.clinic_id = s.clinic_id;
UPDATE reminder t        SET patient_id = s.new_id FROM patient_split s WHERE t.patient_id = s.old_id AND t.clinic_id = s.clinic_id;
UPDATE notification t    SET patient_id = s.new_id FROM patient_split s WHERE t.patient_id = s.old_id AND t.clinic_id = s.clinic_id;

-- the database itself now refuses to share a patient
DROP INDEX idx_clinic_patient_patient;
ALTER TABLE clinic_patient ADD CONSTRAINT clinic_patient_one_clinic UNIQUE (patient_id);
