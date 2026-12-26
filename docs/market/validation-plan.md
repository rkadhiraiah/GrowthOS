# GrowthOS — Customer Discovery & Pilot Validation Plan

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## 1. Validation Goals

Before investing in Sprint 7+ expansion features or paid marketing, validate:
1. Severity of after-hours lead drop-off and manual booking errors.
2. Willingness to migrate reception workflows onto a shared WhatsApp inbox + native calendar.
3. Preference for transparent pass-through Meta/LLM costs over bundled credit markups.
4. Trust threshold for AI-assisted replies and booking drafts (`L0`–`L2`).
5. Agency appetite for multi-tenant client dashboards proving *Cost per Confirmed Booking*.

## 2. Customer Interview Script (15 Interviews: 10 Owners/Managers, 5 Agencies)

### Context & Current Workflow
1. Walk me through the last 5 customer enquiries that came in on WhatsApp or Instagram — from first message to confirmed visit.
2. What happens to messages that arrive after 8 PM or on Sundays?
3. How many tools or notebooks does your front desk check to confirm a single slot?
4. When did you last have a double booking, missed reminder, or forgotten follow-up? What did it cost?

### Acquisition & Attribution
5. How much do you spend monthly on Instagram/Facebook ads or WhatsApp broadcasts?
6. Today, how do you know which ad or broadcast actually produced a *completed visit*?
7. If you work with an agency, what single number makes you renew or cancel them?

### Messaging, Compliance & AI Trust
8. Have you ever worried about getting blocked on WhatsApp or sending promos to someone who opted out?
9. Would you trust an AI assistant to answer pricing and availability? What action would you *never* let an AI do without your approval?
10. Do you prefer customers clicking a quick list of available time slots on WhatsApp or chatting freely?

### Pricing & Switching
11. What do you currently pay per month across your WhatsApp tool, CRM, booking software, and Meta fees?
12. How do you feel about paying a flat monthly platform fee while paying Meta's official message charges directly with zero markup?
13. What would make switching from your current tool feel too risky or time-consuming?

### For Agencies Only
14. How many clinic/salon clients do you manage, and how do you separate their WhatsApp accounts and reports today?
15. What would a single dashboard showing Spend -> Leads -> Bookings -> Revenue per client change in your client pitch?

## 3. Pilot Validation Plan (8 Weeks, 5–10 Design Partners)

| Phase | Weeks | Activity | Exit Metric |
| :--- | :---: | :--- | :--- |
| **Recruit & Baseline** | 1–2 | Onboard 5 clinics/salons (1–2 branches each); record 30-day baseline enquiry volume, response time, and booking count. | Signed pilot consent + data/DPDP notice + baseline logged. |
| **Shadow & Sandbox** | 3 | Load service catalogue, branch hours, and templates; staff test full flow using Mock Adapter before connecting live WABA. | Staff completes 5 test bookings & 1 reschedule in < 10 min. |
| **Live Deterministic Slice** | 4–6 | Enable live WhatsApp enquiry -> deterministic booking -> confirmation -> reminder + dashboard analytics. | >= 50 real enquiries processed; 0 double bookings; 0 opt-out violations. |
| **Controlled AI Trial** | 7–8 | Enable Support/Booking AI at `L1`/`L2` (drafts + approval queue only); measure edit rate & approval time. | >= 60% draft acceptance rate; 0 policy violations; pilot pricing commitment check. |

## 4. Go / No-Go Criteria After Pilot

- **GO to Phase 2 Build:** >= 3 of 5 pilots agree to convert to paid plan; measurable drop in median response time; zero critical security/compliance defects.
- **ITERATE:** Engagement is high in inbox but low in booking conversion -> refine WhatsApp interactive flows and slot UX before expanding channels.
- **PIVOT SEGMENT:** Clinics have strict vertical EMR lock-in -> test salons/spas/fitness studios/coaching centers as faster-adopting beachhead.
