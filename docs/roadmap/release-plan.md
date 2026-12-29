# GrowthOS — Release Plan

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  

| Version | Target End | Scope | Gate |
| :--- | :---: | :--- | :--- |
| **`v0.0.1` (Current)** | End of S1 | Approved foundation: PRD, `GOS-001`–`020`, `NFR-001`–`010`, architecture, DB, OpenAPI draft, hardware-aware Compose, Sprint 2 backlog | Sprint 1 exit checklist verified |
| **`v0.1.0`** | End of S2 | Running `services/backend/` + `apps/web/` + PG container + CI | Modulith + Flyway `V1` + CI green |
| **`v0.5.0`** | End of S6 | Working deterministic vertical slice: onboarding -> CRM/leads -> WhatsApp inbox -> catalogue -> concurrency-safe booking (`GOS-001`–`008`) | Concurrent booking + webhook replay + Playwright E2E |
| **`v0.7.0`** | End of S7 | Authorized Agentic AI foundation, AI-assisted booking & human approval queue (`GOS-010`–`012`) | Prompt-injection eval + approval gate + AI-off booking test |
| **`v0.9.0`** | End of S10 | Broadcasts/automation, Meta ads drafts, analytics & customizable dashboard (`GOS-009`, `GOS-013`–`017`) | Consent filter + no unapproved spend |
| **`v1.0.0-rc.1` (Pilot RC)** | End of S12 | Hardened MVP release candidate ready for controlled mock-mode pilot (`GOS-001`–`017`, `SEC-S11-08` fixed, 3-container staging stack, DR scripts, pilot docs) | Zero Critical/High defects; **external 5-business pilot validation pending** |
| **`v2.0.0`** | Phase 3 | Multi-agent orchestration (`GOS-018`), Agency (`GOS-019`), Enterprise (`GOS-020`) | Pilot PMF & enterprise demand |
