# GrowthOS — Privacy, Messaging & Platform Compliance

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Notice:** Engineering compliance design baseline — *not formal legal advice*. Have qualified counsel review customer Terms of Service, Privacy Notice, and DPDP filings prior to public commercial launch.

---

## 1. India Digital Personal Data Protection (DPDP) Act, 2023

Mobile phone numbers, names, emails, appointment histories, and WhatsApp chat transcripts constitute **Digital Personal Data** under India's DPDP Act, 2023.

| DPDP Obligation | GrowthOS Control |
| :--- | :--- |
| **Notice & Free, Specific, Informed Consent (Sec. 5–6)** | `consent_records` captures `notice_version`, `channel`, `category` (`MARKETING` vs `UTILITY`), `source`, `timestamp`, and proof metadata. Blanket hidden terms are disallowed. |
| **Data Principal Rights — Access & Erasure (Sec. 11–12)** | Planned API/admin workflow to export customer profile JSON and erase/anonymize PII (`erased_at`) while retaining anonymized accounting/booking counts where legally required. |
| **Reasonable Security Safeguards (Sec. 8)** | TLS in transit, AES-256-GCM encryption for secrets, RBAC, tenant isolation, audit logs, automated backups, and vulnerability scanning. |
| **Breach Response Readiness** | Structured security audit logs + documented incident response contact & runbook before live pilot launch. |
| **Grievance Redressal (Sec. 13)** | Tenant settings store designated Grievance Officer name/email rendered in opt-in/privacy notices. |
| **Data Fiduciary vs Data Processor** | Each pilot business acts as the **Data Fiduciary** for its customers; GrowthOS operates as a **Data Processor** under a Data Processing Agreement (DPA). |

## 2. Official Meta / WhatsApp Business Messaging Policies

1. **Official API Only:** Use only Meta's official WhatsApp Business Platform (Cloud API) or authorized BSP channels. Zero browser scraping or unofficial libraries.
2. **Explicit Opt-In:** Businesses must obtain clear prior opt-in before sending business-initiated templates, clearly stating what message categories the user agrees to receive.
3. **Instant Opt-Out:** Inbound keywords (`STOP`, `UNSUBSCRIBE`, `OPTOUT`, configurable localized variants) immediately record `OPTED_OUT`, reply with confirmation, and cancel pending queued marketing sends.
4. **24-Hour Customer Service Window:** Free-form replies permitted only within 24 hours of the last inbound user message. Outside that window, only Meta-approved templates are sent.
5. **Template Integrity:** Never send promotional content disguised under a `UTILITY` or `AUTHENTICATION` template.
6. **Quality & Frequency Caps:** Apply sensible per-contact broadcast cooldown caps to protect tenant WABA quality ratings.

## 3. Meta Advertising & Financial Policy Compliance

- Never launch, scale, or activate paid advertising expenditure automatically without explicit human approval by an authorized role (`BUSINESS_OWNER` or delegated approver).
- Separate organic publishing (`social_posts`) from paid campaigns (`campaigns`).
- Comply with Meta Marketing API developer terms and token scoping (least privilege).

## 4. Open-Source License Compliance

- Maintain a Bill of Materials (SBOM / Maven license check / `npm` license check) in CI.
- **Permissive/commercial-safe core:** Apache-2.0, MIT, BSD-3-Clause, PostgreSQL License, MPL-2.0 (unmodified library), EPL-2.0 (test deps).
- **Copyleft caution:** Track AGPLv3 tools (e.g., Grafana OSS operated internally unmodified; MinIO avoided per `ADR-0004`). Never copy AGPL server code into GrowthOS source.

## 5. Data Retention Defaults (Configurable per Tenant)

| Data Category | Default Pilot Retention | Notes |
| :--- | :--- | :--- |
| Audit & Security Logs | 365 days | Append-only, PII masked. |
| Raw Inbound Webhook Payloads | 30 days | Replay/debug window; domain records stored separately. |
| Conversation Transcripts | Configurable (default 24 months) | Erasable on valid DPDP request. |
| Inactive Unconverted Leads | Configurable (default 18 months) | Periodic review/purge job. |
| Backups | 30 days rolling | Expired backups rotated out automatically. |
