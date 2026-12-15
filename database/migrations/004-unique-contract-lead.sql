-- Run the duplicate check documented in database/migrations/README.md first.
-- This adds a uniqueness constraint while leaving the existing lead_id index intact.
-- Multiple standalone contracts may keep lead_id = NULL.
ALTER TABLE trigger_contract
    ADD UNIQUE KEY uk_trigger_contract_lead_id (lead_id);
