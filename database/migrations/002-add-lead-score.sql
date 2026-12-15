-- Additive migration for existing MySQL databases.
-- Existing leads start at score 0 and receive calculated scores after the
-- application starts with the migration applied.
ALTER TABLE trigger_lead
    ADD COLUMN lead_score INT NOT NULL DEFAULT 0,
    ADD COLUMN score_updated_at DATETIME NULL;
