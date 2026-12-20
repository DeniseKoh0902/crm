-- READ-ONLY DIAGNOSTIC. Contains SELECT statements only. Never run automatically.
-- Run manually, only against a database chosen by the data owner.
--
-- Q2: Contracts whose customer differs from the linked lead's customer (audit finding, issue 6).
SELECT c.contract_id,
       c.lead_id,
       c.customer_id AS contract_customer_id,
       l.customer_id AS lead_customer_id
FROM trigger_contract c
JOIN trigger_lead l ON l.lead_id = c.lead_id
WHERE c.customer_id IS NULL
   OR c.customer_id <> l.customer_id
ORDER BY c.contract_id;
