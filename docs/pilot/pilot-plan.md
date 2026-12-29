# GrowthOS — Controlled Pilot Plan (`v1.0.0-rc.1`)

**Document Status:** Ready for Execution (0 of 5 external businesses onboarded yet)
**Branch / Baseline:** `feature/sprint-12-pilot-launch` (based on `main` @ `07b0d71`, PR #9)
**Target Segment:** Appointment-based service businesses in India (salons, clinics, wellness studios, home services)

---

## 1. Objectives & Clear Separation of Validation Types

GrowthOS Sprint 12 explicitly separates two distinct milestones:
1. **Technical Readiness (Verified in this Sprint):** Automated tests, staging Compose deployment behind Nginx, security review (`SEC-S11-08` closed), backup/restore drill, performance baseline, and end-to-end mock-adapter customer journey.
2. **Customer Validation (Requires Real Pilot Execution):** Recruiting 5 real businesses, observing actual onboarding and weekly usage, logging errors/feedback, and testing willingness to pay. **Technical green tests do not establish product-market fit.**

## 2. Pilot Scope & Guardrails
- **Target cohort:** **5** appointment-based service businesses in separate isolated tenants.
- **Duration:** 4 weeks active usage (Week 1 onboarding, Weeks 2–4 operational usage & feedback).
- **Safe defaults during Phase 1 pilot:**
  - `growthos.broadcast.live-enabled=false` (mock adapter only until Meta WABA review + written approval).
  - `growthos.ads.live-enabled=false` (mock adapter only; zero autonomous ad spend).
  - `growthos.ai-provider=mock` (zero mandatory LLM inference fees; core booking works with AI disabled).
- **Data hygiene:** No real customer PII, phone numbers, or business secrets committed to Git.

## 3. Proposed Pilot Validation Targets
*Note: These are internal validation goals, not industry benchmarks.*

| Metric | Proposed Target | Current Actual Status |
| :--- | :---: | :---: |
| Pilot businesses onboarded | `5` | `0 / 5` (recruiting pending) |
| Businesses using GrowthOS weekly | `>= 3` | Pending pilot |
| Core workflow completion rate | `>= 90%` | Pending pilot (`100%` in mock E2E) |
| Critical security incidents | `0` | `0` (verified in staging/tests) |
| Unintended paid API / ad spend calls | `0` | `0` (`live-enabled=false` enforced) |
| Willingness-to-pay discussions held | `>= 5` | `0 / 5` (pending pilot) |
| Businesses expressing willingness to pay | `>= 2` | `0 / 5` (pending pilot) |

## 4. Roles & Exit Path
- **Product Owner / Pilot Coordinator:** Recruitment, consent collection, weekly check-ins, Go/No-Go sign-off.
- **Engineering / On-Call:** Incident response (`SEV-1`–`SEV-3`), daily health & backup checks, rollback execution.
- **Pilot Participant:** Completes usability checklist, logs friction/bugs, joins Week 2 & Week 4 debrief.
- **Decision Gate:** Formal assessment recorded in [go-no-go-decision.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/pilot/go-no-go-decision.md).
