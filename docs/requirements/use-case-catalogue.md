# Use-case catalogue

**Source:** group report *CBSE AA (2).pdf*, section 5.1 (pages 6–10). Proposed use cases are
reproduced from the report with formatting and clarity improvements only. Where the report is
silent or ambiguous, this is marked **[Clarification needed]** rather than filled in.
Existing (inherited) use cases are taken from the report's "Existing use cases" lines; their
flows describe the behaviour observed in the inherited code (`spring-boot-app/`).

**Both implementations** (`spring-boot-app/` and `osgi-app/`) must implement every use case below
with the same business rules. Implementation status is tracked in `application-parity-matrix.md`.

**Type:** *New* = new function proposed by the group · *Modified* = existing function changed by
the group · *Existing* = inherited from the original CRM and reproduced in both implementations.
CRUD is one use case (one set of functions), never four.

**ID stability:** IDs are permanent. New use cases get the next free number; numbers are never reused.

| Module | Student (matric) | Use cases |
|---|---|---|
| M1 Customer and User Management | Denise Koh Wei Sin (23004977) | M1-UC01 … M1-UC12 |
| M2 Sales Pipeline | Shaif Ahmad Bin Tufail Ahmad (24067901) | M2-UC01 … M2-UC09 |
| M3 Customer Support | Shahir Izzat Danial Bin Mohd Aziz Shah (23004934) | M3-UC01 … M3-UC08 |
| M4 Contract Management | Xie Jia (23054220) | M4-UC01 … M4-UC08 |
| M5 Marketing Campaign | Tan Yi Tong (23004954) | M5-UC01 … M5-UC06 |
| X Inherited, not yet assigned to a module | **Group to decide (G11)** | X-UC01 … X-UC08 |

---

## M1 — Customer and User Management (Denise Koh Wei Sin, 23004977)

### M1-UC01 Segment customers — *New*
- **Actor:** Manager
- **Preconditions:** Customers exist.
- **Main flow:** 1. Manager names a segment. 2. Manager sets criteria on city, state, country or position. 3. System lists matching customers. 4. Manager saves the segment.
- **Alternative flow:** No customer matches → the criteria must be changed (the segment is not saved as matching nobody). **[Clarification needed]** whether an empty segment may be saved at all, given M5-UC01 warns on empty segments.
- **Expected result:** The segment is saved.

### M1-UC02 Detect duplicate customers — *New*
- **Actor:** Manager
- **Preconditions:** Customers exist.
- **Main flow:** 1. Manager runs duplicate detection. 2. System groups customer records that share the same email or phone.
- **Alternative flow:** No duplicates → an empty list is shown.
- **Expected result:** Duplicate groups are listed.

### M1-UC03 Merge duplicate customers — *New*
- **Actor:** Manager
- **Preconditions:** A duplicate group exists.
- **Main flow:** 1. Manager picks the record to keep. 2. System moves all linked records (e.g. leads, tickets, contracts) to the kept record. 3. System removes the other record.
- **Alternative flow:** Any failure → all changes are rolled back.
- **Expected result:** One record holds all the data.
- **Note:** the exact set of linked records (leads, tickets, contracts, customer login, settings, campaign events) must be listed in the module specification. **[Clarification needed]**

### M1-UC04 Import customers from CSV — *New*
- **Actor:** Manager
- **Preconditions:** A CSV file is ready.
- **Main flow:** 1. Manager uploads the file. 2. System validates each row. 3. System saves the valid rows.
- **Alternative flow:** Invalid rows are reported with reasons (e.g. an invalid email, report test TC1.3).
- **Expected result:** Valid customers are saved.

### M1-UC05 Export customers to CSV — *New*
- **Actor:** Manager
- **Preconditions:** Customers exist.
- **Main flow:** 1. Manager selects export. 2. System generates the CSV file.
- **Alternative flow:** No records → the file contains the header row only.
- **Expected result:** The CSV file is downloaded.

### M1-UC06 View user activity audit log — *New*
- **Actor:** Manager
- **Preconditions:** User actions have been recorded.
- **Main flow:** 1. Manager opens the audit log. 2. Manager filters by user, action or date. 3. System shows the matching entries.
- **Alternative flow:** No match → an empty list. An employee opening the log is denied access (report test TC1.4).
- **Expected result:** Entries are shown unchanged (read-only).
- **Note:** which actions are recorded must be defined. **[Clarification needed]**

### M1-UC07 Log in with credentials — *Existing*
- **Actor:** Manager, Employee, Customer
- **Preconditions:** The account exists and has a password set.
- **Main flow:** Employees and managers log in at `/login`; customers at `/customer-login`. System checks the BCrypt password and starts a session with the user's roles.
- **Alternative flow:** Wrong credentials → returned to the login page. Inactive or suspended account → account-status page.
- **Expected result:** The user reaches the dashboard for their role.

### M1-UC08 Log in with Google — *Existing*
- **Actor:** Manager, Employee
- **Preconditions:** Google OAuth credentials are configured for the application.
- **Main flow:** User chooses Google login; Google authenticates; system links the Google account to the CRM user and stores the granted scopes.
- **Alternative flow:** Google refuses or is not configured → the user stays on the login page.
- **Expected result:** The user is logged in through Google.
- **Scope:** Google features are **PENDING LECTURER CONFIRMATION (L1)** for the OSGi version.

### M1-UC09 Manage users and roles — *Existing* (CRUD set)
- **Actor:** Manager
- **Preconditions:** Manager is logged in.
- **Main flow:** Manager lists users, views a user, registers a new user with a role (an invitation email is sent), and updates a user's role or status.
- **Alternative flow:** Duplicate username or email → validation error.
- **Expected result:** User records and roles are stored.

### M1-UC10 Control page access — *Existing (partially implemented in the inherited code)*
- **Actor:** Manager
- **Preconditions:** Users exist.
- **Main flow (inherited code):** Access is enforced by role-based URL rules (MANAGER, EMPLOYEE, CUSTOMER). A manager page `/manager/urls` lists pages next to a user selector.
- **Observed gap:** That page submits to `/admin/roles`, but no such endpoint exists, so per-user page access cannot be saved.
- **Expected result:** Each role can reach only its own pages. **[Clarification needed]** whether the group expects per-user page assignment to work.

### M1-UC11 Manage customers — *Existing* (CRUD set)
- **Actor:** Manager, Employee
- **Preconditions:** User is logged in.
- **Main flow:** List customers (own, or all for a manager), view details, create a customer (optionally with a login invitation), delete a customer (manager only).
- **Alternative flow:** Validation errors are shown on the form.
- **Observed gap:** No customer *update* endpoint exists in the inherited code, although an update template exists.
- **Expected result:** Customer records are maintained.

### M1-UC12 Manage own profile — *Existing*
- **Actor:** Employee, Manager, Customer
- **Main flow:** The user opens their profile and updates personal details.
- **Expected result:** The profile is saved.

---

## M2 — Sales Pipeline (Shaif Ahmad Bin Tufail Ahmad, 24067901)

Detailed business rules: `sales-pipeline-parity.md`.

### M2-UC01 Calculate lead priority score — *New*
- **Actor:** System
- **Preconditions:** A lead is saved.
- **Main flow:** System adds points for status, contact details and recent actions, then stores the score.
- **Alternative flow:** Missing data scores zero for that item.
- **Expected result:** The score is shown on the lead.

### M2-UC02 View pipeline board — *Modified* (extends lead status)
- **Actor:** Employee (report); the implementation also serves managers, who see all leads.
- **Preconditions:** Leads exist.
- **Main flow:** Employee opens the board; system groups leads by stage.
- **Alternative flow:** An empty stage shows no cards.
- **Expected result:** The pipeline is displayed.

### M2-UC03 Move lead between stages — *Modified* (extends the lead action log with stage history)
- **Actor:** Employee (manager also permitted)
- **Preconditions:** The lead is assigned.
- **Main flow:** Employee moves a card; system validates the stage and records history.
- **Alternative flow:** An invalid stage is rejected. A contract-linked lead cannot be moved (rule CL-2).
- **Expected result:** The stage and its history are updated.

### M2-UC04 Mark lead as won or lost — *New*
- **Actor:** Employee (manager also permitted)
- **Preconditions:** The lead is open.
- **Main flow:** Employee selects the outcome and gives a reason if lost.
- **Alternative flow:** Lost without a reason is rejected. A contract-linked lead cannot be marked LOST (rule CL-1).
- **Expected result:** The outcome is saved.

### M2-UC05 Convert won lead to contract — *New*
- **Actor:** Employee (manager also permitted)
- **Preconditions:** The lead is won.
- **Main flow:** Employee selects convert; system opens a contract form pre-filled with lead and customer data; employee saves.
- **Alternative flow:** Already converted → the existing contract is shown.
- **Expected result:** A contract is created and linked to the lead.

### M2-UC06 View sales forecast report — *New*
- **Actor:** Manager
- **Preconditions:** Scored leads with estimated values exist.
- **Main flow:** Manager selects a period; system sums estimated value weighted by score.
- **Alternative flow:** No data → the forecast is zero.
- **Expected result:** The report is displayed.
- **Open requirement:** leads have no estimated-value field today (see `sales-pipeline-parity.md`, decision G12).

### M2-UC07 Manage leads — *Existing* (CRUD set, including lead status)
- **Actor:** Manager, Employee
- **Main flow:** Create, view, update and delete leads, including status (`meeting-to-schedule`, `scheduled`, `archived`, `success`, `assign-to-sales`), phone and attachments.
- **Expected result:** Lead records are maintained.

### M2-UC08 Assign lead to employee — *Existing*
- **Actor:** Manager (an employee may assign only to themselves)
- **Expected result:** The lead appears in the employee's assigned leads.

### M2-UC09 View lead action history — *Existing, modified by M2-UC03*
- **Actor:** Manager, Employee
- **Main flow:** The lead detail page shows the recorded actions. The pipeline adds stage and outcome history entries.
- **Expected result:** History is listed in time order.

---

## M3 — Customer Support (Shahir Izzat Danial Bin Mohd Aziz Shah, 23004934)

### M3-UC01 Update ticket status — *Modified* (allowed transitions + status history)
- **Actor:** Employee
- **Preconditions:** The ticket exists.
- **Main flow:** Employee picks a status; system checks the transition, saves it and records history.
- **Alternative flow:** A disallowed transition is rejected (e.g. closed → in-progress, report test TC3.1).
- **Expected result:** Status and history are updated.
- **Note:** the full allowed-transition table over the existing statuses (`open, assigned, on-hold, in-progress, resolved, closed, reopened, pending-customer-response, escalated, archived`) must be defined. **[Clarification needed]**

### M3-UC02 Set SLA deadline — *New*
- **Actor:** Manager
- **Preconditions:** The ticket is open.
- **Main flow:** Manager sets the deadline by date or by priority rule.
- **Alternative flow:** A past date is rejected.
- **Expected result:** The deadline is saved.

### M3-UC03 Auto-escalate overdue ticket — *New*
- **Actor:** System scheduler
- **Preconditions:** An open ticket has a deadline.
- **Main flow:** Scheduler checks deadlines and sets overdue tickets to the existing `escalated` status.
- **Alternative flow:** Resolved or closed tickets are skipped.
- **Expected result:** The ticket is escalated and staff are notified.
- **Dependency:** how scheduled notifications are sent (decision G13).

### M3-UC04 Submit customer satisfaction survey — *New*
- **Actor:** Customer
- **Preconditions:** The customer's own ticket is resolved.
- **Main flow:** Customer gives a rating and a comment.
- **Alternative flow:** A second submission is rejected.
- **Expected result:** The survey is saved.

### M3-UC05 Search knowledge base — *New*
- **Actor:** Employee or Customer
- **Preconditions:** Articles exist.
- **Main flow:** Actor enters a keyword; system lists matching articles.
- **Alternative flow:** No match → a message is shown.
- **Expected result:** Articles are displayed.
- **Note:** how articles are created and maintained is not described in the report. **[Clarification needed]**

### M3-UC06 Manage tickets — *Existing* (CRUD set, including priority and status)
- **Actor:** Manager, Employee
- **Expected result:** Ticket records are maintained.

### M3-UC07 Assign ticket — *Existing*
- **Actor:** Manager
- **Expected result:** The ticket appears in the employee's assigned tickets.

### M3-UC08 Ticket email notifications — *Existing*
- **Actor:** System (triggered by an employee's update)
- **Main flow:** When configured fields change, the customer is emailed using the selected email template.
- **Dependency:** in the inherited code this works only for users logged in with Google (Gmail API).

---

## M4 — Contract Management (Xie Jia, 23054220)

### M4-UC01 Submit contract for approval — *New*
- **Actor:** Employee
- **Preconditions:** A contract draft exists.
- **Main flow:** Employee submits; system marks the contract pending.
- **Alternative flow:** Missing fields block submission.
- **Expected result:** The contract awaits approval.

### M4-UC02 Approve or reject contract — *New*
- **Actor:** Manager
- **Preconditions:** The contract is pending.
- **Main flow:** Manager reviews and approves, or rejects with a reason.
- **Alternative flow:** A rejection without a reason is refused.
- **Expected result:** The decision is recorded.

### M4-UC03 View contract version history — *New*
- **Actor:** Employee
- **Preconditions:** The contract has been saved.
- **Main flow:** Employee opens the history and selects a version.
- **Alternative flow:** Only one version → the current version is shown.
- **Expected result:** The version is displayed. Each edit stores a new version (report test TC4.3).

### M4-UC04 Send renewal and expiry alerts — *Modified* (fixes and extends the existing expiration checker)
- **Actor:** System scheduler
- **Preconditions:** Active contracts have end dates.
- **Main flow:** Scheduler finds contracts ending within 30 days and sends alerts.
- **Alternative flow:** Already-alerted contracts are skipped.
- **Expected result:** Each alert is sent once.
- **Dependency:** decision G13 (email delivery for scheduled jobs).

### M4-UC05 View contract value report — *New*
- **Actor:** Manager
- **Preconditions:** Contracts exist.
- **Main flow:** Manager selects a period; system totals contract value by status.
- **Alternative flow:** No data → zero totals.
- **Expected result:** The report is displayed.

### M4-UC06 Manage contracts — *Existing* (CRUD set: amount, dates, description, status)
- **Actor:** Manager, Employee
- **Expected result:** Contract records are maintained.

### M4-UC07 Attach contract files — *Existing*
- **Actor:** Manager, Employee
- **Main flow:** Upload attachments, stored in the database; optionally also saved to Google Drive (Drive scope is pending L1).

### M4-UC08 Customer views own contracts — *Existing*
- **Actor:** Customer
- **Main flow:** The customer portal lists the customer's contracts and shows contract details.
- **Known defect:** the details page does not check ownership (audit finding N1).

---

## M5 — Marketing Campaign (Tan Yi Tong, 23004954)

### M5-UC01 Create campaign — *New*
- **Actor:** Employee
- **Preconditions:** An email template and a customer segment (M1-UC01) exist.
- **Main flow:** Employee names the campaign, selects a template and a segment, and saves.
- **Alternative flow:** Empty segment → a warning is shown.
- **Expected result:** A draft campaign is saved.

### M5-UC02 Schedule campaign — *New*
- **Actor:** Employee
- **Preconditions:** A draft exists.
- **Main flow:** Employee sets a send time.
- **Alternative flow:** A past time is rejected.
- **Expected result:** The campaign is scheduled.

### M5-UC03 Send scheduled campaign — *New*
- **Actor:** System scheduler
- **Preconditions:** The send time is reached.
- **Main flow:** System gets the customer IDs from the segment and emails each customer.
- **Alternative flow:** Failed addresses are logged.
- **Expected result:** The campaign is marked sent; one email per customer (report test TC5.3).
- **Dependency:** decision G13 (email delivery for scheduled jobs).

### M5-UC04 Record open and click — *New*
- **Actor:** Customer
- **Preconditions:** A campaign email has been received.
- **Main flow:** Customer opens the email or clicks a link; system records the event.
- **Alternative flow:** Blocked images → the open is not recorded.
- **Expected result:** The event is saved.
- **Constraint:** tracking links must reach the running application; on a `localhost` demo only clicks made from the same machine can be recorded.

### M5-UC05 View open and click results — *New*
- **Actor:** Employee
- **Preconditions:** The campaign has been sent.
- **Main flow:** Employee opens the results; system shows totals and rates.
- **Alternative flow:** No events → zero is shown.
- **Expected result:** Results are displayed.

### M5-UC06 Manage email templates — *Existing* (CRUD set, drag-and-drop builder)
- **Actor:** Manager, Employee
- **Expected result:** Email templates are stored and reusable by campaigns.

---

## X — Inherited functionality not assigned to a module (decision G11)

The lecturer requires the *same complete application* in both frameworks, so these inherited
features need an owner for the OSGi port, or an approved scope decision.

| ID | Inherited function | Scope status |
|---|---|---|
| X-UC01 | Gmail: send, drafts, inbox/sent/trash, delete | **PENDING LECTURER CONFIRMATION (L1)** |
| X-UC02 | Google Drive: list, create file/folder, share, delete | **PENDING LECTURER CONFIRMATION (L1)** |
| X-UC03 | Google Calendar: list, create, edit, delete meetings (lead/ticket meetings) | **PENDING LECTURER CONFIRMATION (L1)** |
| X-UC04 | Google service consent settings | **PENDING LECTURER CONFIRMATION (L1)** |
| X-UC05 | Email notification settings for leads, tickets and contracts (employee and customer) | In scope; owner to be decided |
| X-UC06 | Customer portal: dashboard, my tickets, my leads and their details | In scope; owner to be decided |
| X-UC07 | Employee/manager dashboard (counts, recent items) and weather widget | Dashboard in scope; **weather widget PENDING LECTURER CONFIRMATION (L2)** |
| X-UC08 | Account setup: self-registration, set password (employee/customer), change password | In scope; owner to be decided (suggested M1) |
