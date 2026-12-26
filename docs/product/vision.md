# GrowthOS — Product Vision

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Owner:** Chief Product Officer & Product Management  

## 1. Vision Statement

**Enable every service business to acquire, converse with, book, and retain customers through messaging channels they already use — powered by open-source-first software and safe, human-approved AI agents.**

Customers should never need to install a business's standalone mobile app. From discovering an advertisement on Instagram or Facebook to messaging on WhatsApp, choosing a service, confirming an appointment slot, receiving reminders, and re-booking, the entire customer journey takes place natively inside supported messaging channels.

## 2. The Problem We Solve

Appointment-based service businesses in India (clinics, dental practices, salons, spas, fitness studios, diagnostic labs, repair centers, coaching institutes) lose substantial revenue across disconnected tools:

1. **Fragmented stack:** Separate tools for Meta ads, WhatsApp broadcasts, reception calendars, spreadsheets/CRM, and follow-ups cause dropped leads and broken attribution.
2. **Manual booking friction:** Staff answer repetitive enquiries ("price?", "available today?", "location?") manually on personal or unmanaged WhatsApp numbers, delaying responses and causing double bookings.
3. **Opaque ROI:** Businesses spend on Meta ads without reliably tracing ad click -> WhatsApp chat -> booked appointment -> completed service -> revenue.
4. **Unpredictable SaaS & markup costs:** Existing providers layer per-seat charges, contact overages, opaque AI credit pools, and markups on top of Meta's official message fees.
5. **Unsafe or brittle AI:** Bolted-on chatbots hallucinate availability, ignore consent rules, or take actions without staff approval and audit trails.

## 3. Product Pillars

| Pillar | Description |
| :--- | :--- |
| **Zero-App Customer Experience** | Customers interact exclusively via official messaging channels (WhatsApp Business Platform first, Instagram/Messenger next). |
| **Three-Engine Core** | A modular monolith separating the **Business Engine** (CRM, catalogue, bookings, campaigns, billing), **Automation Engine** (deterministic events, rules, retries, schedules), and **Agentic AI Engine** (model-independent, tool-controlled, approval-gated agents). |
| **Deterministic First, AI Second** | Every critical business operation (booking, availability check, opt-out handling, consent enforcement) works deterministically without AI. AI augments intent recognition, drafting, summarization, and workflow coordination. |
| **Multi-Tenant & Agency Ready** | Strict logical tenant isolation (`tenant_id` everywhere), supporting single businesses, multi-branch brands, and marketing agencies managing client tenants. |
| **Transparent Economics** | Separate open-source software licensing from hosting/infrastructure, Meta messaging fees, Meta ad spend, and LLM inference costs. Never bundle opaque markups or assume external APIs are free. |
| **Policy & Safety by Design** | Official Meta/WhatsApp APIs only, explicit opt-in tracking, instant opt-out handling, DPDP Act 2023 alignment, no unapproved ad spend, and human approval for sensitive AI actions (L2–L4). |

## 4. Target Segments & Phased Focus

- **Beachhead (Phase 1 / MVP):** Appointment-based service businesses in India (1–5 branches; salons, dental/aesthetic clinics, physio/wellness studios, coaching/consulting) where WhatsApp is the primary customer communication channel.
- **Expansion (Phase 2):** Multi-location service chains, retail/D2C businesses with catalogue-led enquiries, and boutique marketing agencies managing Meta ads + WhatsApp for 5–50 SMB clients.
- **Enterprise (Phase 3):** Large franchises and enterprise organizations requiring SSO/SCIM, custom retention policies, regional data residency, dedicated infrastructure options, SLAs, and custom ERP/CRM connectors.

## 5. Strategic Principles & Non-Goals

### Core Commitments
- Open-source-first architecture with permissive commercial-SaaS-compatible licenses.
- API-first development with OpenAPI contracts and mock adapters for all paid external APIs.
- Low operating cost through a Spring Boot modular monolith on shared PostgreSQL before extracting microservices.
- Model-provider independence via Spring AI abstraction and optional local Ollama inference.
- Human-in-the-loop governance for sensitive AI actions and all live advertising spend.

### Explicit Non-Goals (MVP)
- Building an unrestricted drag-and-drop page builder (MVP uses schema-driven dashboard layouts and widgets).
- Supporting unofficial WhatsApp Web scraping or automated browser messaging.
- Launching standalone consumer mobile apps.
- Premature distributed microservices or Kubernetes multi-region federation.
- Unsupervised autonomous ad spend execution or unsolicited cold bulk messaging.

## 6. Success Horizon

| Horizon | Timeframe | Primary Outcome |
| :--- | :--- | :--- |
| **Foundation** | Sprints 1–2 | Architecture, multi-tenant core, auth, local Docker stack, CI pipeline, and mock adapters operational. |
| **Vertical Slice** | Sprints 3–6 | Working end-to-end WhatsApp enquiry -> service lookup -> slot check -> deterministic booking -> confirmation -> dashboard analytics. |
| **MVP Pilot** | Sprints 7–10 | Consent-based broadcasts, Meta Ads mock + draft/read integration, basic automation workflows, L0–L2 AI agents with approval queue, customizable widget dashboard. |
| **Pilot Ready** | Sprints 11–12 | Security hardening, observability dashboards, load & isolation tests, E2E Playwright suite, pilot onboarding playbook, and release readiness sign-off. |
