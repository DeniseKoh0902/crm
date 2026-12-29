-- Module 1 test data for UC-2 and UC-3. Import customers-test.csv in the app BEFORE running this file.
-- It only touches the customers from that CSV, and running it twice does not add the records twice.
USE crm;
SET @old_safe_updates = @@SQL_SAFE_UPDATES;
SET SQL_SAFE_UPDATES = 0;

-- A "Same email" pair. The app does not let two customers use one email, so it is set here.
UPDATE customer SET email = 'priya.nair@example.com' WHERE email = 'priya.old@example.com';

-- Records of "Ahmad Faiz bin Omar": 2 leads, 1 ticket, 1 contract
INSERT INTO trigger_lead (customer_id, user_id, employee_id, name, phone, status, created_at)
SELECT c.customer_id, c.user_id, c.user_id, n.name, c.phone, 'scheduled', NOW()
FROM customer c JOIN (SELECT 'TEST Website project' AS name UNION ALL SELECT 'TEST Mobile app project') n
WHERE c.email = 'faiz.omar@example.com'
  AND NOT EXISTS (SELECT 1 FROM trigger_lead l WHERE l.name = n.name);

INSERT INTO trigger_ticket (subject, description, status, priority, customer_id, manager_id, employee_id, created_at)
SELECT 'TEST Cannot log in', 'Test ticket', 'open', 'high', c.customer_id, c.user_id, c.user_id, NOW()
FROM customer c
WHERE c.email = 'faiz.omar@example.com'
  AND NOT EXISTS (SELECT 1 FROM trigger_ticket t WHERE t.subject = 'TEST Cannot log in');

INSERT INTO trigger_contract (subject, status, description, start_date, end_date, amount, lead_id, user_id, customer_id, created_at)
SELECT 'TEST Website contract', 'active', 'Test contract', '2026-01-01', '2027-12-31', 5000, l.lead_id, c.user_id, c.customer_id, NOW()
FROM customer c JOIN trigger_lead l ON l.customer_id = c.customer_id AND l.name = 'TEST Website project'
WHERE c.email = 'faiz.omar@example.com'
  AND NOT EXISTS (SELECT 1 FROM trigger_contract k WHERE k.subject = 'TEST Website contract');

-- One ticket for "Ahmad Faiz", so both customers in the pair have records
INSERT INTO trigger_ticket (subject, description, status, priority, customer_id, manager_id, employee_id, created_at)
SELECT 'TEST Change address', 'Test ticket', 'open', 'low', c.customer_id, c.user_id, c.user_id, NOW()
FROM customer c
WHERE c.email = 'ahmad.faiz@example.com'
  AND NOT EXISTS (SELECT 1 FROM trigger_ticket t WHERE t.subject = 'TEST Change address');

SET SQL_SAFE_UPDATES = @old_safe_updates;

SELECT c.customer_id, c.name, c.email,
       (SELECT COUNT(*) FROM trigger_lead l WHERE l.customer_id = c.customer_id) AS leads,
       (SELECT COUNT(*) FROM trigger_ticket t WHERE t.customer_id = c.customer_id) AS tickets,
       (SELECT COUNT(*) FROM trigger_contract k WHERE k.customer_id = c.customer_id) AS contracts
FROM customer c WHERE c.email LIKE '%@example.com' ORDER BY c.customer_id;
