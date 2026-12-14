-- Additive migration for existing MySQL databases.
-- Existing lead data and trigger_lead.status are preserved; old leads receive
-- the provisional NEW pipeline stage without interpreting their legacy status.
ALTER TABLE trigger_lead
    ADD COLUMN pipeline_stage VARCHAR(32) NOT NULL DEFAULT 'NEW';
