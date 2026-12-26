# ADR-0006: Official WhatsApp Business Platform & Mandatory Mock Adapter

- **Status:** Accepted
- **Date:** 2026-12-27

## Context
Unofficial WhatsApp Web automation tools violate Meta Terms of Service, risk permanent phone bans, and fail security/compliance expectations. At the same time, requiring live Meta Business verification and paid message credits blocks local development, onboarding demos, and offline CI tests.

## Decision
1. Integrate **exclusively** with the official **Meta WhatsApp Business Platform (Cloud API)** in production (never unofficial automation).
2. Enforce the 24-hour customer service window, approved template requirements, explicit opt-in records, instant `STOP` opt-out processing, and `X-Hub-Signature-256` verification inside the backend messaging module.
3. Provide a `@Profile({"local", "test"})` **`MockWhatsAppAdapter`** supporting inbound simulation, referral metadata (`ctwa_clid`), delivery status callbacks, and outbound message inspection with zero external API keys.

## Consequences
- **Positive:** Full platform compliance, zero ban risk from automation shortcuts, frictionless developer/CI testing and sales demos.
- **Negative:** Requires real Meta Business verification & template approval timeline before pilot businesses go live (tracked as an external dependency).
