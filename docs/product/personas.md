# GrowthOS — User Personas & Roles

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## 1. Platform Role Matrix

| Role Code | Role Name | Scope | Primary Responsibility |
| :--- | :--- | :--- | :--- |
| `PLATFORM_SUPER_ADMIN` | Platform Super Admin | Global platform | Tenant lifecycle, plan quotas, global feature flags, incident & compliance oversight, audit inspection (no silent tenant data mutation without break-glass audit). |
| `BUSINESS_OWNER` | Business Owner | Tenant (all branches) | Subscription & billing visibility, WhatsApp/Meta account connection, ad spend & AI budget approvals, team role assignment, business KPI review. |
| `BUSINESS_ADMIN` | Business Administrator | Tenant (all branches) | Service catalogue, pricing, business hours, branch setup, dashboard customization, template management, automation rules, consent & retention settings. |
| `MARKETING_MANAGER` | Marketing Manager | Tenant (assigned or all branches) | Lead funnels, Meta campaign read/draft creation, consent-based WhatsApp broadcasts, social publishing calendar, attribution analytics. |
| `SALES_AGENT` | Sales Agent | Tenant / Branch | Lead qualification, follow-up tasks, WhatsApp enquiry replies, booking assistance, conversion logging. |
| `SUPPORT_AGENT` | Customer Support Agent | Tenant / Branch | Shared inbox triage, appointment rescheduling/cancellation, complaint resolution, AI-to-human handoff handling. |
| `BRANCH_MANAGER` | Branch Manager | Single or assigned branches | Branch availability/staff schedules, daily appointment queue, walk-in/WhatsApp bookings, branch-level revenue & utilization reports. |
| `CUSTOMER` | Customer | External (Messaging Channel) | Zero-app participant interacting over WhatsApp/Instagram/Messenger; gives/revokes consent, browses services, books/reschedules/cancels appointments. |
| `AI_AGENT` | AI Agent (System Principal) | Tenant-scoped, policy-bound | Executes authorized tools within an explicit autonomy level (L0–L4), role ceiling, token/tool budget, and human approval gate. |

## 2. Detailed Personas

### P1 — Kavya, Clinic / Salon Owner (`BUSINESS_OWNER`)
- **Profile:** Runs a 2-branch dental & aesthetic clinic in Bengaluru (12 staff, ~600 enquiries/month via Instagram ads & WhatsApp).
- **Goals:** Stop losing Instagram ad leads after business hours; know exact cost per confirmed booking; approve ad spend and AI behavior without living in spreadsheets.
- **Pain Points:** Receptionists juggle personal phones and paper registers; agencies send vanity click reports; afraid of spam bans or wrong appointment promises from chatbots.
- **Success Indicator:** Weekly overview dashboard shows Enquiries -> Confirmed Bookings -> Revenue by campaign and branch, with zero surprise ad charges or spam violations.

### P2 — Rohan, Operations Administrator (`BUSINESS_ADMIN`)
- **Profile:** Manages services, pricing, branch timings, doctor/stylist schedules, and WhatsApp templates across locations.
- **Goals:** Update a service price or holiday schedule once and reflect it immediately in booking availability and WhatsApp replies.
- **Pain Points:** Updating calendars, PDFs, and chatbot trees separately causes stale quotes and double bookings.
- **Success Indicator:** Changes to service duration, capacity, or slot rules take effect instantly across API, dashboard, and WhatsApp flows.

### P3 — Ananya, Marketing Manager (`MARKETING_MANAGER`)
- **Profile:** In-house marketer or agency executive managing Meta ads, festive WhatsApp broadcasts, and organic Instagram/Facebook posts for one or more businesses.
- **Goals:** Draft campaigns, segment opted-in customers, schedule consent-compliant reminders/offers, and prove booked-appointment conversions.
- **Pain Points:** Export/import CSV workflows between Meta Ads, WhatsApp BSPs, and Google Sheets; accidental sends to opted-out users.
- **Success Indicator:** Can target only actively opted-in cohorts with transparent Meta fee estimation before submission and explicit spend/send approval.

### P4 — Suresh, Front-Desk / Support Agent (`SUPPORT_AGENT` / `SALES_AGENT`)
- **Profile:** Handles 80–150 WhatsApp messages/day during peak hours on desktop and mobile web.
- **Goals:** Fast shared inbox, one-click slot booking/rescheduling, clear conversation context (past visits, consent status, assigned branch, AI draft suggestions).
- **Pain Points:** Switching tabs between WhatsApp Web and booking calendars; missing handoffs when a bot gets stuck.
- **Success Indicator:** Resolves or books an enquiry in under 60 seconds with full customer history visible alongside the thread.

### P5 — Meera, Branch Manager (`BRANCH_MANAGER`)
- **Profile:** Oversees the Indiranagar branch schedule, 5 service providers, daily bookings, cancellations, and no-shows.
- **Goals:** Zero double bookings, real-time view of branch capacity, quick handling of sick-leave reschedules.
- **Pain Points:** Head office dashboards mix branch numbers together; no clear visibility into branch-specific drop-offs.
- **Success Indicator:** Branch-filtered calendar and daily operations view with instant reschedule notifications via WhatsApp.

### P6 — Priya, End Customer (`CUSTOMER`)
- **Profile:** Discovers a skincare clinic ad on Instagram at 9:30 PM; expects immediate answers on WhatsApp without downloading an app or creating a password.
- **Goals:** Check service price, find a Saturday morning slot, book in 3–4 taps/messages, get confirmation and location pin, easily reschedule or reply `STOP`.
- **Pain Points:** Broken links, forced app installs, slow replies, spam promotions after one enquiry.
- **Success Indicator:** Completes a booking in under 2 minutes inside WhatsApp and receives immediate confirmation + easy opt-out control.

### P7 — Vikram, Agency Account Lead (Multi-Tenant `BUSINESS_OWNER` / `MARKETING_MANAGER` across clients)
- **Profile:** Runs a boutique digital marketing agency in Hyderabad servicing 15 local clinics and salons.
- **Goals:** Switch cleanly between client tenants with zero data leakage, standardize booking & lead-tracking dashboards, and prove client retention via real booked revenue.
- **Pain Points:** Maintaining separate disconnected logins and billing wallets per client; compliance liability if one client's data leaks into another's workspace.
- **Success Indicator:** Tenant-switched management with strict RBAC isolation, white-label dashboard presets, and per-tenant cost/usage transparency.

### P8 — GrowthOS Platform Operator (`PLATFORM_SUPER_ADMIN`)
- **Profile:** Internal engineering/operations lead monitoring system health, queue lag, webhook delivery errors, tenant quotas, and security events.
- **Goals:** Keep multi-tenant uptime high, detect abusive traffic or failing providers quickly, and verify backups/migrations safely.
- **Pain Points:** No visibility into noisy neighbors or stuck automation workflows.
- **Success Indicator:** Prometheus/Grafana dashboards show per-module latency, DLQ depth, webhook signature failures, and tenant quota utilization.

### P9 — Authorized AI Agent (`AI_AGENT`)
- **Profile:** Logical system principal representing agents such as Booking Agent, Support Agent, Sales Agent, or Analytics Agent.
- **Constraints:** Always bound to a single `tenant_id`, explicit autonomy tier (`L0`–`L4`), tool allowlist, token budget, tool-call ceiling, and human approval policy. Never holds raw database credentials or bypasses service authorization.
