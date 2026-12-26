# GrowthOS — API Contract Guide

**Document Status:** Draft v0.1 (Sprint 1 Foundation)  
**Date:** 2026-12-27  
**Machine-Readable Spec:** [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml)  

## 1. Conventions
- **Base URI:** `/api/v1` (URI versioning; additive changes only within `v1`).
- **Format:** JSON (`application/json`), UTF-8, ISO-8601 UTC timestamps (`2026-12-27T10:30:00Z`), UUIDv7 IDs.
- **Money:** Integer minor units (`priceMinor` in paise for `INR`) + ISO 4217 `currency` (`"INR"`).
- **Pagination:** `?page=0&size=20&sort=createdAt,desc` returning `{ items, page, size, totalItems, totalPages }`.
- **Errors:** RFC 9457 Problem Details (`application/problem+json`) with `type`, `title`, `status`, `detail`, `correlationId`, and optional `fieldErrors[]`. Never leaks stack traces or SQL.

## 2. Security & Tenant Resolution (`NFR-001`)
- All non-public endpoints require `Authorization: Bearer <JWT>`.
- **`tenant_id` is NEVER trusted from client query/body/header parameters.** It is resolved strictly from the verified JWT membership (or verified `phone_number_id` lookup on WhatsApp webhooks).
- Foreign-tenant IDs return `404 Not Found` (anti-enumeration) or `403 Forbidden` (branch-scope violation).
- Webhook endpoints verify `X-Hub-Signature-256` against raw request bytes in constant time (`401` on failure).

## 3. Idempotency (`NFR-002`, `NFR-003`)
- Mutating booking creation accepts optional header `Idempotency-Key` (UUID/string scoped to `tenant_id`). Replaying returns the original booking result safely.
- Inbound WhatsApp webhooks deduplicate on `(tenant_id, provider_message_id)`.

## 4. MVP Endpoint Groups

| Domain | Prefix | Linked Features |
| :--- | :--- | :--- |
| Auth & Onboarding | `/auth/*`, `/onboarding/*`, `/tenants/current`, `/branches/*` | `GOS-001`, `GOS-002` |
| CRM & Leads | `/customers/*`, `/customers/{id}/consent`, `/leads/*` | `GOS-003`, `GOS-008` |
| Business & Catalogue | `/service-categories/*`, `/services/*`, `/branches/{id}/hours` | `GOS-006` |
| Availability & Bookings | `/availability/slots`, `/bookings/*` | `GOS-007` |
| WhatsApp & Shared Inbox | `/channels/whatsapp/*`, `/webhooks/whatsapp/{channelKey}`, `/conversations/*` | `GOS-004`, `GOS-005` |
| Basic Analytics | `/analytics/overview` | `GOS-009` |
| Agentic AI & Approvals | `/agents/*`, `/agent-tools`, `/approvals/*` | `GOS-010`, `GOS-011`, `GOS-012` |
| Dev Simulator *(non-prod only)* | `/dev/mock-whatsapp/inbound` | `NFR-009` |

## 5. Planned Sprint 2+ Contract Workflow
Starting in Sprint 2, Springdoc OpenAPI generates the live spec from backend annotations (`/v3/api-docs`), and CI compares it against the committed `openapi.yaml` to prevent unreviewed breaking changes for `apps/web`.
