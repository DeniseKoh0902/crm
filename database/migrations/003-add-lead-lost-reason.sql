-- Additive migration for existing MySQL databases.
-- Existing leads retain their stage and receive NULL until a lead is marked LOST.
ALTER TABLE trigger_lead
    ADD COLUMN lost_reason VARCHAR(200) NULL;
