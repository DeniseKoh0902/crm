-- READ-ONLY DIAGNOSTIC. Contains SELECT statements only. Never run automatically.
-- Run manually, only against a database chosen by the data owner.
--
-- Q1: Legacy contract-linked leads whose pipeline stage is not WON (rules CL-4/CL-5).
-- Migration 001 gave every pre-existing lead the stage NEW, so contracts linked before the
-- Sales Pipeline existed appear here. Do NOT update these rows automatically; see
-- database/reconciliation/README.md.
SELECT l.lead_id,
       l.name,
       l.pipeline_stage,
       l.status        AS legacy_status,
       l.lost_reason,
       c.contract_id,
       c.status        AS contract_status,
       c.created_at    AS contract_created_at
FROM trigger_lead l
JOIN trigger_contract c ON c.lead_id = l.lead_id
WHERE l.pipeline_stage <> 'WON'
ORDER BY l.lead_id;
