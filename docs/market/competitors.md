# GrowthOS — Competitor Research & Comparison

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Research Policy:** Distinguishes **verified** public capabilities/pricing (checked Dec 2026) from **assumptions/inferences**. Vendor pricing changes frequently — re-verify directly on vendor pricing pages before commercial positioning decisions.

---

## 1. Executive Market Landscape

The WhatsApp & conversational CRM market serving India divides into three clusters:
1. **WhatsApp-First SMB / BSP Tools (India-strong):** WATI, AiSensy, Interakt, Gallabox, Zoko.
2. **Omnichannel & Workflow Platforms (Global/APAC):** Respond.io, SleekFlow.
3. **Full CRM Suites (Add-on / Ecosystem Messaging):** HubSpot, Zoho.

## 2. Underlying Official Platform Fee Baseline (Verified Context)

Meta bills per **delivered message** (rather than the legacy 24-hour conversation window). Publicly cited India (`+91`) INR Meta list rates (exclusive of **18% GST** and any BSP markup):
- **Marketing:** ~₹0.8631 / delivered message
- **Utility:** ~₹0.115 / delivered message (volume tiers apply)
- **Authentication:** ~₹0.115 / delivered message (volume tiers apply)
- **Service (user-initiated window):** First **1,000 messages/month free** per business phone number; ~₹0.115 thereafter
- **Inbound user-to-business messages:** Free

*Source note: Verify directly against Meta's official WhatsApp Business Platform Rate Card before billing integration.*

---

## 3. Verified Competitor Matrix

| Competitor | Target Customers | Pricing Structure (Publicly Reported) | Messaging & Broadcasting | Ads Capabilities | AI & Automation | CRM / Analytics / Customization | Enterprise & Ecosystem |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **WATI** | Support-heavy & campaign-focused SMBs / mid-market | Monthly billing: Growth ₹2,999/mo (3 users), Pro ₹6,499/mo (5 users), Business ₹18,499/mo (5 users); lower on quarterly/annual. Credit wallet for Meta fees. | Official WhatsApp API, shared inbox, broadcasts (15k to unlimited), templates. | Click-to-WhatsApp ad tracking integrations *(exact draft/spend management limited — **verify**)*. | Chatbot builder, automation triggers, Astra AI features. | Contact management, tags, webhooks, broadcast analytics. | Multi-agent routing, webhooks, CRM integrations. |
| **AiSensy** | Budget D2C brands, retailers, high-volume broadcasters (India) | Free Forever (limited live chat), Basic ₹1,500/mo (1 owner + 5 agents), Pro ₹3,200/mo, Enterprise custom; extra agents ₹750/mo. Provider markup (~₹1.09 mktg, ~₹0.145 utility/auth reported). | Official WhatsApp API, bulk broadcasts, live chat. | Click-to-WhatsApp ads workflow highlighted in ecosystem *(verify full ad-spend control)*. | Flow automation on Pro+ tiers. | Basic CRM attributes, campaign delivery metrics. | Enterprise custom plans, API integrations. |
| **Interakt** | D2C / e-commerce SMBs (India) | Monthly: Starter ₹999/mo (IG only on monthly; WA needs qtr/yr), Growth ₹2,799/mo (WA + IG, unlimited agents), Advanced ₹3,799/mo. Slight Meta markup (~₹0.958 mktg reported on Growth). | WhatsApp + Instagram, catalogs, broadcasts, native payments. | Meta ads lead capture *(verify depth)*. | FAQ automation, branching flows & custom API calls (Advanced). | Catalog-centric CRM, D2C order tracking. | Strong Shopify/WooCommerce focus. |
| **Gallabox** | Lead-gen, sales pipelines, appointment/service SMBs (India) | Billed quarterly/annually: Basic ₹2,999/mo eq. (3 users, 500 AI credits), Essential ₹6,999/mo eq. (6 users, 2k AI credits), Advanced ₹16,999/mo eq. (10 users, 8k AI credits). Markups ~₹0.9926 mktg / ₹0.1323 util-auth. | Official WhatsApp API, shared inbox, broadcasts, sequences. | Lead attribution integrations *(verify native ad drafting)*. | Visual chatbot flows, AI credits pool. | Sales pipeline tracking, team routing, webhooks. | Multi-user permissions, CRM connectors. |
| **Respond.io** | Mid-market & enterprise omnichannel ops | Billed primarily by **Monthly Active Contacts (MACs)** + tier-locked features (Starter basic inbox; AI & advanced workflows on Growth/Advanced); overages apply. | Broadest omnichannel: WA, IG, FB, TikTok, Web Chat, Email, VoIP calls. | Click-to-chat ad entry & conversion signals. | AI Agents, AI Assist, AI Summaries (credit-based), calendar booking integrations (Calendly/Google Calendar). | Rich lifecycle stages, deep workflow builder, analytics. | Native HubSpot/Salesforce integrations, enterprise routing. |
| **SleekFlow** | Social-commerce & service businesses (APAC/Global) | MAC-based tiers + user caps + AI credit consumption (AgentFlow on Pro+). | WA, IG, Live Chat, Email, SMS, LINE, WeChat. | Social commerce funnel entry. | AgentFlow AI agents for cart construction & service bookings. | Contact segmentation, in-chat payments (Stripe). | Shopify, Stripe, HubSpot, Salesforce. |
| **Zoko** | Shopify-first D2C brands | Flat platform tier + conversation structures; add-on micro-fees for select flows; Meta fees separate. | WhatsApp-first (IG as add-on), broadcasts, catalogs, COD-to-prepaid. | Limited outside Shopify attribution *(assumption — verify)*. | ChatGPT-powered automation, order/cart recovery flows. | Order/cart-centric analytics. | Deep Shopify sync; lighter non-Shopify CRM. |
| **HubSpot** | Mid-market to enterprise scaling organizations | Expensive Marketing/Customer Platform Pro (~$800–$1,200+/mo + mandatory onboarding & seats); WhatsApp capacity/3rd-party connectors extra. | Official Meta WA channel + partner connectors (e.g., Octopods), shared inbox. | Native Meta Ads sync & attribution (core strength). | Breeze AI Customer Agent (HubSpot Credits), deep behavioral workflows. | Best-in-class unified timeline, custom objects, reporting. | Broad enterprise app marketplace, SSO, governance. |
| **Zoho** | Value-conscious SMBs to large enterprises | Zoho CRM starts ~$14/user/mo (annual); Zoho Campaigns prepaid WA credits for messaging. | Official Cloud API + Zoho Campaigns mass messaging + Team Inbox add-ons. | Zoho ecosystem ad integrations via separate modules. | Zia predictive AI & workflow rules. | Deep customizable CRM, modular apps (Desk, Bookings, Campaigns). | Massive suite; UX can feel fragmented across sub-apps. |

---

## 4. Verified Capabilities vs Assumptions

### Verified Findings (Public Sources)
- Indian BSPs layer **platform subscriptions + per-agent fees + slight per-message markups** (~₹0.09–₹0.23 above Meta's ~₹0.8631 India marketing list rate) on top of Meta's official fees.
- **Interakt**, **Zoko**, and **SleekFlow** skew strongly toward **D2C/Shopify/e-commerce** rather than appointment-based local service businesses.
- **HubSpot** provides strong ad-to-CRM attribution, but its Pro tier cost is out of reach for typical 1–5 branch Indian SMBs.
- **Respond.io** and **SleekFlow** rely on **MAC-based pricing**, which can become unpredictable during high-volume festive broadcast spikes.
- **Zoho** is affordable and broad, but requires stitching together separate apps (CRM + Campaigns + Desk + Bookings) with a steeper UX learning curve.

### Hypotheses / Assumptions Requiring Direct Validation
- Most 1–5 branch Indian clinics/salons still manage slot booking in separate calendars/registers rather than inside their WhatsApp tool (**validate in interviews**).
- Owners strongly prefer **zero-markup transparent Meta pass-through** + predictable seat/tenant pricing over MAC overages (**validate via pricing experiments**).
- Human-approval-gated AI (`L2` approval queue) builds more owner trust than autonomous "fully hands-off" chatbots (**validate in pilot demos**).
- Boutique Indian agencies want a single multi-tenant workspace where they can prove **Cost per Confirmed Booking** (not just CPL) to retain clinic/salon clients (**validate with 5 agency interviews**).

## 5. Sources Referenced
- Public vendor pages and pricing analyses for WATI, AiSensy, Interakt, Gallabox, Respond.io, SleekFlow, Zoko, HubSpot, and Zoho (retrieved via web search, Dec 2026).
- Meta WhatsApp Business Platform India INR rate-card summaries and DPDP Act 2023 compliance overviews (Dec 2026).
- *Note:* Always confirm exact live currency, GST treatment, and tier limits directly on each vendor's official pricing page before publishing external comparison materials.
