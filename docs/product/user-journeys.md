# GrowthOS — Customer & Operator User Journeys

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## Journey 1: Business Onboarding & Setup (Vertical Slice Entry)

```mermaid
flowchart LR
    A["Business signs up"] --> B["Tenant & owner role created"]
    B --> C["Create branch & hours"]
    C --> D["Add service categories & catalogue"]
    D --> E["Configure availability slots"]
    E --> F["Connect WhatsApp (Mock or Official API)"]
    F --> G["Dashboard ready with checklist"]
```

- **Actors:** Business Owner, Business Administrator.
- **Happy Path:** Register business -> auto-provision isolated `tenant_id` -> create default branch, working hours, and services (name, duration, price, capacity) -> connect WhatsApp Business adapter (Mock in dev/sandbox, Official Cloud API credentials when ready) -> verify webhook health -> land on Overview dashboard with onboarding progress.
- **Key Failure/Edge Cases:** Duplicate business slug/email; invalid Meta webhook verify token; incomplete availability rules prevent booking confirmation until resolved.

---

## Journey 2: Customer Enquiry -> WhatsApp Booking -> Dashboard Conversion (MVP Core Slice)

```mermaid
sequenceDiagram
    actor C as Customer (WhatsApp)
    participant WA as WhatsApp Adapter
    participant BE as Business Engine
    participant AE as Automation Engine
    participant DB as PostgreSQL

    C->>WA: Sends "Hi, I want to book a consultation"
    WA->>BE: Signed webhook -> idempotency check
    BE->>DB: Upsert Customer, Conversation, Lead (tenant_id)
    BE->>WA: Service catalogue prompt / options
    C->>WA: Selects Service ("Consultation")
    WA->>BE: Query real-time availability
    BE->>DB: Check branch hours, capacity, existing bookings
    BE->>WA: Present available time slots
    C->>WA: Selects slot (e.g., Sat 10:30 AM)
    BE->>DB: Atomic slot lock + create Booking (CONFIRMED)
    BE->>AE: Emit BookingConfirmed event
    AE->>WA: Send confirmation message & reminder schedule
    BE->>DB: Record Lead->Booking conversion metric
```

- **Deterministic Guarantee:** This entire journey works without any LLM/AI dependency using structured keywords, interactive buttons/lists, and deterministic state transitions.
- **Concurrency Handling:** If two customers select the exact same last slot simultaneously, PostgreSQL constraints/locking ensure exactly one succeeds and the second customer is prompted to pick another open slot.
- **Duplicate Webhook Handling:** Provider `message_id` idempotency prevents duplicate replies, duplicate leads, or duplicate bookings when Meta retries a webhook.
- **Optional AI Enhancement (Post-deterministic):** Booking Agent (L1/L2) interprets free-text messages like "Need a haircut tomorrow evening near Indiranagar" and maps them to structured service/slot tool calls, subject to policy validation.

---

## Journey 3: Appointment Rescheduling & Cancellation

- **Trigger:** Customer messages "Reschedule" / "Cancel" or Support Agent edits booking from dashboard.
- **Flow:** Identify active booking -> check cancellation/reschedule window policy -> release old slot atomically -> (if reschedule) lock new slot -> emit `BookingRescheduled` / `BookingCancelled` -> send WhatsApp utility confirmation -> log audit event and update dashboard utilization.

---

## Journey 4: Consent-Based Broadcast Campaign

- **Actors:** Marketing Manager, Business Owner (approver).
- **Flow:**
  1. Draft broadcast campaign selecting an approved WhatsApp message template.
  2. Select target customer segment (system **automatically excludes** opted-out, revoked-consent, or unconsented contacts).
  3. System computes **estimated Meta per-message cost** (using configurable rate card, e.g., India INR marketing template rate, clearly flagged as estimate exclusive of GST/provider changes).
  4. Submit for **explicit approval** (Business Owner/Admin).
  5. Schedule dispatch -> Automation Engine throttles outbound requests respecting tier limits and retries transient 429/5xx failures -> tracks `SENT`, `DELIVERED`, `READ`, `FAILED`, and attributed replies/bookings.
- **Compliance Gate:** Zero messages dispatched to contacts without recorded `OPTED_IN` status for the message category. Any inbound `STOP`/`UNSUBSCRIBE` immediately flips consent to `OPTED_OUT` and cancels pending queued marketing jobs.

---

## Journey 5: Meta Advertising Draft, Attribution & Revenue Tracking

- **Actors:** Marketing Manager, Business Owner.
- **Flow:**
  1. Connect Meta Ad Account (Mock adapter in dev; authorized Graph API token in production).
  2. Read existing campaigns, ad sets, spend, impressions, clicks.
  3. Create a **campaign draft** inside GrowthOS (status `DRAFT_LOCAL` — **never** launches spend automatically).
  4. Capture incoming referral metadata (`ctwa_clid` / UTM / campaign ID) on WhatsApp inbound webhooks or lead forms.
  5. Link Lead -> Conversation -> Booking -> Revenue record.
  6. Overview & Analytics dashboards compute Cost per Lead (CPL), Cost per Confirmed Booking, and Attributed Revenue.
- **Safety Gate:** Activating live ad spend requires explicit human approval, role verification, and audit logging.

---

## Journey 6: Human-in-the-Loop AI Agent Workflow & Handoff

- **Actors:** Customer, AI Agent (`AI_AGENT`), Support/Sales Agent, Business Owner.
- **Flow:**
  1. Inbound message routed to Support/Booking Agent configured at `L0` (read/explain), `L1` (recommend), or `L2` (prepare action for approval).
  2. `AgentOrchestrator` checks tenant policy, tool allowlist, token budget, and prompt-injection guards.
  3. Read-only tools (e.g., `services.list`, `availability.getSlots`) execute under tenant scope.
  4. Sensitive/mutating actions (e.g., refund, bulk broadcast draft, ad draft activation, discount override, or L2 booking confirmation) generate an `ApprovalRequest`.
  5. Human reviews diff/rationale in dashboard approval queue -> **Approve** or **Reject** -> full trace (prompt hash, tool calls, actor, latency, token cost) saved to `agent_audit_logs`.
  6. On low confidence, negative sentiment, explicit "talk to human", or policy block -> immediate handoff to Support Agent shared inbox with conversation summary.

---

## Journey 7: Customizable Business Dashboard (Schema-Driven)

- **Actors:** Business Admin, Business Owner, Branch Manager.
- **Flow:** Choose predefined role template (`Owner Executive`, `Branch Operations`, `Marketing Attribution`) -> toggle/reorder/resize schema-defined widgets (Bookings Today, Lead Funnel, Channel Spend vs Revenue, Pending Approvals, Conversation SLA) -> optionally add custom fields on Leads/Customers -> save layout scoped to tenant and role/user.
