# GrowthOS — Zero-Cost & Free-Tier Deployment Options

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  

> **Critical Cost Policy:** Free-tier hosting covers **small MVP demos and validation only**. External **WhatsApp Business API per-message fees**, **Meta advertising spend**, and **commercial LLM inference APIs** are **NEVER free** at commercial volume and must always be budgeted separately.

---

## 1. Realistic Zero-Cost Deployment Options (Re-verify Vendor Terms Before Deploying)

| Option | Component(s) | Typical Free-Tier Strengths | Key Limits / Trade-offs | Best Fit |
| :--- | :--- | :--- | :--- | :--- |
| **Local Host + Tunnel (Demo)** | Full GrowthOS via Docker Compose on i5/16 GB laptop + temporary HTTPS tunnel (e.g., Cloudflare Tunnel) | ₹0 cost, full RAM control, fast iteration | Only online while laptop is awake; not for 24×7 pilots | Internal demos, Sprint 2–10 reviews |
| **Oracle Cloud Always Free (ARM)** | VM + Docker Compose (Backend + PG + reverse proxy) | Generous Always Free ARM RAM/CPU when capacity is available in region | Strict region availability & idle-reclamation rules; credit card verification required | **Strongest ₹0 pilot candidate** if account provisioned |
| **GitHub Pages / Cloudflare Pages / Netlify** | Static `apps/web` React SPA | Fast global CDN, TLS included, ₹0 static hosting | Frontend only (requires separate backend URL) | Hosting `apps/web` cleanly |
| **Supabase / Neon Free Tier** | Managed PostgreSQL (`pgvector` supported on many tiers) | ₹0 managed DB with automated basic backups | Storage caps (~500 MB), pause-on-inactivity (free tiers), connection limits | Lightweight MVP demo DB |
| **Render / Fly.io / Koyeb Free/Hobby** | Small OCI container (`services/backend`) | Easy Git push deploys, TLS included | Free tiers spin down after idle (slow cold start breaks 2s Meta webhook ACK!), strict RAM caps (~512 MB) | Non-webhook staging demos only |

## 2. Recommended MVP Cost Ladder

| Stage | Target Hosting Cost | Setup |
| :--- | :---: | :--- |
| **Development (S1–S10)** | **₹0 / mo** | Local Docker Compose (PG only) + native backend/frontend + **mock adapters** |
| **Demo / Early Preview** | **₹0 / mo** | Static SPA (Cloudflare/GitHub Pages) + local/free-tier VM + mock adapters |
| **Real 24×7 Webhook Pilot (S12+)** | **₹0 (Oracle Always Free)** *or* **~₹400–₹800/mo low-cost VPS** | Single small Linux VPS (2 vCPU, 2–4 GB RAM) running Caddy TLS + Backend + PostgreSQL (`pgvector`) + automated off-box backup |

## 3. Separate Non-Free External Costs (Budget Transparently)

| External Service | Free for Local Dev? | Production Reality |
| :--- | :---: | :--- |
| **WhatsApp Business Platform (Meta)** | Yes via `MockWhatsAppAdapter` | Official per-delivered-message INR fees (+ 18% GST) — see [competitors.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/competitors.md) |
| **Meta Ads (Facebook / Instagram)** | Yes via `MockMetaAdsAdapter` | Tenant pays Meta directly; **zero auto-spend** |
| **LLM Inference** | Yes via `MockModelProvider` / local Ollama | Cloud APIs bill per token; Ollama uses your CPU/RAM/electricity |
| **Custom Domain & Transactional Email** | Optional | Small annual domain cost (~₹700–₹1,000/yr) when launching publicly |

## 4. Production Safety Notes for Free-Tier Hosts
- **Never** rely on sleeping/cold-starting containers for live Meta WhatsApp webhooks (Meta requires fast HTTP `200` ACK).
- Always set `SPRING_PROFILES_ACTIVE=prod` and configure environment secrets via host secret store (never committed `.env`).
- Never skip daily off-host database backups (`backup-restore.md`) — free-tier VMs can be reclaimed if idle or out of compliance.
