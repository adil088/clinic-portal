-- Chosen by the portal for each visit form, so that saving again after a lost answer does not record the visit twice.
ALTER TABLE visit ADD COLUMN request_id UUID;
CREATE UNIQUE INDEX uq_visit_request ON visit (doctor_id, request_id) WHERE request_id IS NOT NULL;
