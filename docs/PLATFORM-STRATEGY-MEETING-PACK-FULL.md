# Platform Strategy - ServiceNow Expert Meeting Pack

*Combined document - strategic planning only. Not Teachearnest CRM product scope.*

---

# Platform strategy meeting pack (ServiceNow experts)

**Purpose:** Prepare for workshops with ServiceNow practitioners. This folder is **strategic planning only** and is **not** part of the Teachearnest CRM application codebase or release process.

**Do not** treat these documents as implementation specs for the current CRM repo unless explicitly adopted in a separate program.

## How to use

1. Read **09-ONE-PAGER-EXECUTIVE-SUMMARY.md** before the meeting (5 min).
2. Run the meeting from **00-MEETING-AGENDA-AND-OBJECTIVES.md**.
3. Use **02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md** as the live checklist - mark gaps and priorities.
4. Capture outcomes in **08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md**.
5. Send experts **07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md** 24-48 hours ahead (optional).

## Document index

| File | Audience | Use in meeting |
|------|----------|----------------|
| [00-MEETING-AGENDA-AND-OBJECTIVES.md](./00-MEETING-AGENDA-AND-OBJECTIVES.md) | Facilitator | Agenda, timings, success criteria |
| [01-PLATFORM-VISION-AND-POSITIONING.md](./01-PLATFORM-VISION-AND-POSITIONING.md) | All | What we build vs ServiceNow |
| [02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md](./02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md) | Technical + SN experts | Gap / parity workshop |
| [03-PLATFORM-ARCHITECTURE-REFERENCE.md](./03-PLATFORM-ARCHITECTURE-REFERENCE.md) | Architects | Layers, services, events |
| [04-DATA-METADATA-AND-SECURITY-MODEL.md](./04-DATA-METADATA-AND-SECURITY-MODEL.md) | Architects + security | Tables, ACLs, studio |
| [05-MULTI-TENANCY-BILLING-RESIDENCY.md](./05-MULTI-TENANCY-BILLING-RESIDENCY.md) | Product + legal/ops | SaaS models, DPA, regions |
| [06-MODULE-ROLLOUT-ROADMAP.md](./06-MODULE-ROLLOUT-ROADMAP.md) | Product + delivery | Phased apps on platform |
| [07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md](./07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md) | SN experts | Validation questions |
| [08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md](./08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md) | PM | Live notes template |
| [09-ONE-PAGER-EXECUTIVE-SUMMARY.md](./09-ONE-PAGER-EXECUTIVE-SUMMARY.md) | Leadership | Single-page brief |

## Download / share

- **From Git:** Zip this folder: `docs/platform-strategy/` (exclude if your policy keeps strategy docs private).
- **From Cursor/VS Code:** Right-click folder -> Download, or copy files to SharePoint/Teams.
- **PDF:** Open each `.md` in VS Code / Typora / Pandoc, or paste into Word/Google Docs -> Export PDF.

## Relationship to Teachearnest CRM

| Teachearnest CRM (current repo) | This platform program |
|--------------------------------|------------------------|
| Product CRM + partial platform (Studio, ACLs, workflows) | Target **full** metadata-driven PaaS + ITSM-style modules |
| Single-product delivery | Separate roadmap and optionally separate repo later |
| No change required for this meeting pack | Documents only |

---

# One-pager - Enterprise platform strategy (ServiceNow-class SaaS/PaaS)

**Status:** Draft for expert review | **Program:** Separate from Teachearnest CRM product track

## Intent

Build a **multi-tenant SaaS platform** with **PaaS characteristics**: metadata-driven tables, UI, ACLs, workflows, and integrations-so **ITSM, CRM, HR, and custom apps** ship as **scoped modules** without rewriting the kernel each time.

## What ServiceNow gets right (we must match in spirit)

- **Instance / org** as the isolation boundary
- **Scoped applications** with upgradeable packages
- **Dictionary-driven schema** (not only hard-coded entities)
- **ACLs** at table, field, and row level
- **Workflows, SLAs, notifications** as platform services
- **Integration**: REST, import sets, event-driven automation
- **Studio + promotion** dev -> test -> prod

## Our proposed foundation (platform kernel)

Identity & tenancy -> metadata catalog -> UI runtime -> rule engine -> workflow engine -> search -> audit -> integration hub -> job queue -> entitlements/billing hooks.

## Delivery strategy

| Phase | Outcome |
|-------|---------|
| P0 | SaaS org + IAM + audit + tenant-scoped API |
| P1 | Metadata tables/fields + ACL engine + list/form runtime |
| P2 | Business rules + notifications + basic approval flow |
| P3 | First ITSM app (Incident) on platform |
| P4+ | Change, Catalog, KB, CMDB-lite, then CRM/HR as apps |

## Tenancy & compliance (year 1 direction)

- **Default:** Multi-tenant, **regional data plane** (tenant pinned to region at signup)
- **Enterprise option:** Dedicated database or dedicated instance in chosen region
- **Billing:** Plans + **API-enforced entitlements** (seats, modules, usage)

## Ask of ServiceNow experts in this meeting

1. Validate parity matrix - what is **essential vs cosmetic**?
2. Challenge our **ACL and workflow** minimal designs
3. Flag **upgrade/promotion** and **scoped app** pitfalls early
4. Confirm **CMDB** deferral vs ITSM go-live dependencies

## Explicit non-scope for this program (unless reprioritized)

Full Flow Designer parity, Discovery/FM full CMDB, GRC, HRSD full suite, Performance Analytics clone, ServiceNow Store ecosystem.

## Success metric for platform (12-18 months)

A new business application (table + forms + ACLs + flow) deployable by **configuration + package import** in **days**, not a new monolith release.

---

# Meeting agenda - Platform strategy (ServiceNow expert workshop)

**Suggested duration:** 2.5-3 hours (half-day deep dive: 4 hours)

**Attendees (recommended):**

- Your side: Product owner, lead architect, platform/security representative, delivery lead
- Experts: ServiceNow architects (platform + ITSM), optional CMDB/process consultant

---

## Objectives

By end of session we will have:

1. **Validated** our platform scope against ServiceNow's **instance / scope / metadata** model.
2. **Marked** each capability in the parity matrix as: Must (MVP platform) / Should (phase 2) / Won't (explicit) / Unknown (follow-up).
3. **Agreed** tenancy model for year 1 (multi-tenant vs dedicated DB/instance) and residency stance.
4. **Listed** top 10 **risks and blind spots** we would otherwise miss.
5. **Captured** decisions and open questions in the decisions log.

**Non-goals:** Committing to full ServiceNow feature parity; changing Teachearnest CRM sprint plans in this meeting.

---

## Pre-read (send 48h before)

- `09-ONE-PAGER-EXECUTIVE-SUMMARY.md`
- `07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md` (experts skim and annotate)

---

## Agenda

| Time | Topic | Lead | Materials |
|------|--------|------|-----------|
| 0:00-0:15 | Context & goals | Product | One-pager |
| 0:15-0:35 | Vision: SaaS + PaaS, modules on one kernel | Product + Architect | `01-PLATFORM-VISION-AND-POSITIONING.md` |
| 0:35-1:25 | **Parity workshop** - walk capability matrix row by row | SN experts facilitate | `02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md` |
| 1:25-1:35 | Break | | |
| 1:35-2:05 | Architecture & data model critique | Architect | `03`, `04` |
| 2:05-2:25 | Tenancy, billing, residency | Product / Legal | `05` |
| 2:25-2:45 | Module rollout order & dependencies | Delivery | `06` |
| 2:45-3:00 | Risks, decisions, next steps | PM | `08` |

---

## Facilitation tips

- Ask experts: *"What breaks first when customers scale on ServiceNow?"* (ACLs, workflows, upgrades, integrations)
- For each **Must**, ask: *"What is the minimum shippable behavior-not the ServiceNow UI clone?"*
- Record **ServiceNow term -> our term** mapping (e.g. sys_id, update set, scoped app).

---

## Success criteria (checkbox)

- [ ] Parity matrix >= 80% rows have M/S/W/N decision
- [ ] Tenancy + region strategy documented as ADR draft
- [ ] Top 5 "we didn't think of that" items listed
- [ ] Follow-up meeting scheduled if Unknown > 15 items

---

## Suggested deliverables after meeting

1. Updated parity matrix (v1.1) with expert comments
2. Filled decisions log
3. 90-day platform kernel backlog (separate from CRM)

---

# Platform vision and positioning

## 1. Product definition

**Platform:** Multi-tenant cloud that provides shared services for building and running enterprise applications.

**Applications (modules):** Versioned packages that add tables, UI, roles, ACLs, workflows, and integrations-installed per tenant/instance.

**Positioning statement:**  
*An metadata-driven enterprise automation platform (SaaS/PaaS) where ITSM, service catalog, and line-of-business apps share one security, workflow, and integration model.*

## 2. ServiceNow conceptual mapping

| ServiceNow concept | Our planned equivalent |
|--------------------|-------------------------|
| Instance | **Organization** (shared MT) or **Dedicated instance** (enterprise) |
| Scoped application | **App package** (namespace, e.g. `x_acme_itsm`) |
| sys_id | **Globally unique record id** (UUID) |
| Table / Dictionary | **Metadata table + column definitions** |
| Update set / Store app | **App package version + import pipeline** |
| ACL | **Table / field / row security rules** |
| Business rule | **Sync rules on CRUD events** |
| Flow / Workflow | **Flow definition + worker execution** |
| Import set | **Staging table + transform map** |
| CMDB / CI | **CI class tables + relationship types** (phase later) |
| ITIL modules | **Apps**: Incident, Problem, Change, etc. |

## 3. SaaS vs PaaS responsibilities

**SaaS (we operate):** Hosting, upgrades, backups, monitoring, regional stacks, billing, support access controls.

**PaaS (customer + partner extends):** Custom tables, forms, flows, integrations within scope-without forking core code.

## 4. Differentiation (discussion points for experts)

Clarify in meeting whether we compete on:

- Industry vertical (e.g. MSP + CRM unified)
- Geography / data residency / price
- Simpler studio vs full ServiceNow complexity
- AI-assisted builder (optional, not kernel dependency)

## 5. Principles (architecture guardrails)

1. **Fail closed** on authorization  
2. **One ACL engine** for UI, API, reports, export  
3. **Metadata first** for customer extensions  
4. **Events + idempotent workers** for automation  
5. **Tenant context** on every transaction  
6. **Packages are versioned** and upgradeable  

## 6. Relationship to Teachearnest CRM

Teachearnest CRM may **inform** patterns (Studio, list shells, ACL matrix) but the **platform program** has its own backlog and may live in a **separate repository** when the kernel matures. This meeting does **not** reprioritize CRM features.

## 7. Out of scope (initial 18 months) - confirm with experts

- Full discovery-based CMDB reconciliation  
- Native mobile agent app parity  
- Full CSM/FSM/HRSD product suites  
- Marketplace third-party app economy  
- FedRAMP/HIPAA certified environments (unless enterprise deal drives it)

---

# ServiceNow parity - capability matrix (workshop worksheet)

**Instructions:** For each row set **Priority**: `M` Must (platform MVP) | `S` Should (phase 2) | `W` Won't | `U` Unknown  
**Expert notes:** capture in last column during meeting.

Legend - **SN** = common ServiceNow capability area.

---

## A. Platform kernel & tenancy

| ID | Capability | SN reference | Our plan (summary) | P | Expert notes |
|----|------------|--------------|-------------------|---|--------------|
| A1 | Multi-tenant org isolation | Instance / domain | `organization_id` + middleware; optional RLS | | |
| A2 | Dedicated instance / DB tier | Dedicated instance | Enterprise SKU; automated provision | | |
| A3 | Regional data residency | Data centers | Regional shards; tenant->region pin | | |
| A4 | SSO (SAML/OIDC) | SSO | IdP per org; JIT provisioning | | |
| A5 | MFA | MFA policies | TOTP/WebAuthn phase 2 | | |
| A6 | Delegated admin / impersonation | Delegation | Audit-heavy; break-glass only | | |
| A7 | Service accounts / API keys | Integration credentials | Scoped keys + rotation | | |
| A8 | Audit log (who/when/what) | Audit | Field + record history | | |
| A9 | Journal / activity stream | Activity formatter | Per-record timeline | | |
| A10 | File attachments | Attachments | Object storage; virus scan | | |
| A11 | Email inbound/outbound | Email actions | Inbound rules; templates | | |
| A12 | Scheduled jobs | Scheduled jobs | Cron + job queue | | |
| A13 | Event registry / bus | EMS | Domain events -> subscribers | | |
| A14 | Upgrade / release tracks | Patches / upgrades | Versioned platform + app packages | | |

---

## B. Metadata & studio

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| B1 | Table creator (sys_db_object) | Tables & Columns | Metadata tables + physical hybrid storage | | |
| B2 | Column types & dictionary | Dictionary | Text, int, choice, ref, date, journal… | | |
| B3 | Choice lists (sys_choice) | Choices | Central + scoped choices | | |
| B4 | Reference fields | Reference | FK + metadata integrity | | |
| B5 | Form layout designer | Form designer | Sections, related lists | | |
| B6 | List layout / views | List layout | Columns, sort, filter | | |
| B7 | UI policies | UI policy | Show/hide/mandatory on conditions | | |
| B8 | Client scripts | Client script | Phase 2 or sandbox JS | | |
| B9 | Related lists | Related lists | Metadata-driven | | |
| B10 | Encoded query / conditions | Conditions | Filter + ACL conditions | | |
| B11 | Scoped applications | Scoped apps | Namespace + cross-scope ACL | | |
| B12 | App export/import | Update sets / Store | JSON package + pipeline | | |
| B13 | Clone instance (dev) | Clone | Snapshot tenant metadata + optional data | | |
| B14 | Custom tables on upgrade | Merge upgrades | Migration scripts per app version | | |

---

## C. Security (ACLs)

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| C1 | Table ACL (CRUD) | ACL | Role/group based | | |
| C2 | Field ACL (read/write) | Field ACL | Column strip/mask | | |
| C3 | Row-level ACL (conditions) | ACL conditions | Query predicate injection | | |
| C4 | ACL evaluation order / deny wins | ACL order | Document algorithm | | |
| C5 | Roles & groups | Groups / roles | Many-to-many | | |
| C6 | Elevated roles / security admin | admin | Separate elevation audit | | |
| C7 | Data scope (global vs app) | Application scope | Scoped ACL default deny cross-scope | | |
| C8 | Export / report ACL | Reporting ACL | Same engine | | |
| C9 | REST API ACL | ACL | Token + same rules | | |
| C10 | Encryption at rest / in transit | Platform encryption | TLS; KMS per region | | |

---

## D. Automation & process

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| D1 | Business rules (sync) | Business rule | Before/after CRUD | | |
| D2 | Async business rules | Async BR | Queue | | |
| D3 | Workflow / Flow | Flow Designer | State machine MVP -> visual later | | |
| D4 | Approvals (any/all/%) | Approval | Task table + notifications | | |
| D5 | SLAs & timers | SLA | Schedule + pause/on hold | | |
| D6 | On-call / escalation | Escalation | Phase 2 | | |
| D7 | Notifications (email/in-app) | Notifications | Templates + subscriptions | | |
| D8 | UI actions / buttons | UI action | Metadata actions | | |
| D9 | Subflows | Subflow | Reusable flow fragments | | |
| D10 | Script includes / reuse | Script include | Sandboxed library phase 2 | | |

---

## E. Integration

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| E1 | REST API (Table API style) | REST | CRUD + query | | |
| E2 | Webhooks outbound | Outbound REST | Event-driven | | |
| E3 | Import sets | Import sets | Stage -> transform -> target | | |
| E4 | Transform maps | Transform map | Field mapping + scripts | | |
| E5 | MID server / agent | MID | Agent for private network phase 3 | | |
| E6 | Spoke / integration hub | IntegrationHub | Connector framework phase 2 | | |
| E7 | Rate limits / throttling | API limits | Per tenant entitlements | | |

---

## F. ITSM & service management (applications)

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| F1 | Incident management | ITSM Incident | App on platform P3 | | |
| F2 | Problem management | Problem | Phase after Change | | |
| F3 | Change management | Change | CAB approval flows | | |
| F4 | Service catalog | Catalog | Item variables + fulfillment | | |
| F5 | Request fulfillment | RITM | Linked to catalog | | |
| F6 | Knowledge management | Knowledge | KB + linking to incident | | |
| F7 | Major incident | Major incident | Phase 2 | | |
| F8 | Walk-up / agent workspace | Workspace | Dedicated UI phase 2 | | |

---

## G. CMDB & asset

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| G1 | CI classes & hierarchy | CMDB classes | Metadata class extends | | |
| G2 | Relationship types | CI relationships | Rel table + types | | |
| G3 | Service mapping | Service portfolio | Phase 3 | | |
| G4 | Discovery | Discovery | Won't initial / partner | | |
| G5 | Asset / ITAM lite | Asset | Simple asset table early | | |

---

## H. Analytics & portal

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| H1 | Dashboards | Performance Analytics | Widgets + reports MVP | | |
| H2 | Report designer | Reports | Saved queries + export | | |
| H3 | Service portal | Service Portal | Portal phase 2 | | |
| H4 | Virtual agent | Virtual Agent | Optional AI later | | |

---

## I. SaaS commercial

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| I1 | Plans & entitlements | Licensing | Feature flags + limits in API | | |
| I2 | Seat-based billing | User subscription | Stripe/similar | | |
| I3 | Module SKUs | App licenses | Per-app entitlement | | |
| I4 | Usage metering | - | API/storage/flow runs | | |
| I5 | Trial provisioning | - | Time-boxed entitlements | | |

---

## Workshop rollup (fill after meeting)

| Priority | Count | Top gaps |
|----------|-------|----------|
| M | | |
| S | | |
| W | | |
| U | | |

**Top 5 expert warnings:**

1.  
2.  
3.  
4.  
5.

---

# Platform architecture reference

## 1. Logical architecture

```text
+---------------------------------------------------------------------+
| Clients: Web UI | Mobile (later) | REST/GraphQL | Integrations     |
+----------------------------------+----------------------------------+
                                   |
+----------------------------------v----------------------------------+
| Edge: TLS, WAF, rate limit, tenant resolution (subdomain/header)    |
+----------------------------------+----------------------------------+
                                   |
+----------------------------------v----------------------------------+
| API gateway / BFF                                                   |
|   - AuthN session / JWT                                             |
|   - AuthZ -> ACL service (every route)                              |
|   - Entitlements check (plan limits)                                |
+---------------+------------------+----------------------------------+
                |                  |
    +-----------v-----------+  +---v------------------------+
    | Metadata service      |  | Runtime service            |
    | (catalog cache)       |  | CRUD + rules + UI          |
    +-----------+-----------+  +---+------------------------+
                |                  |
    +-----------v------------------v----------------------------------+
    | Domain services (optional split by bounded context)             |
    |   IAM | Studio | Workflow | Notification | Search               |
    +-----------+------------------+----------------------------------+
                |                  |
    +-----------v-----------+  +---v------------------+
    | PostgreSQL            |  | Redis / cache        |
    | (tenant-scoped)       |  | metadata + sessions  |
    +-----------+-----------+  +----------------------+
                |
    +-----------v-----------+  +------------------+  +---------------+
    | Object storage        |  | Search (OpenSearch)|  | Message queue |
    | attachments           |  | per region         |  | workers       |
    +-----------------------+  +------------------+  +---------------+
```

## 2. Request path (read record)

1. Resolve **tenant** + **user** + **roles/groups**
2. Load **table metadata** (cache)
3. **ACL**: table read + row conditions -> SQL predicates
4. Execute query with `organization_id` + ACL predicates
5. **Field ACL**: mask columns in response
6. Audit if sensitive table

## 3. Request path (write record)

1. Entitlements (quota, module enabled)
2. ACL create/write + field ACL
3. **Business rules (before)** - sync validation
4. Transactional persist + audit diff
5. Emit **domain event** (after commit)
6. Workers: workflows, notifications, search index, webhooks

## 4. Workflow worker

- Consumes events idempotently (`event_id`, `step_id`)
- Loads flow definition version bound at start or "latest" policy (document choice)
- Creates tasks, waits for timers (scheduled jobs), updates record via API (not bypass ACL)

## 5. Metadata cache invalidation

- On studio publish: bump `catalog_version` for tenant (or global for system apps)
- Runtime pods subscribe / poll invalidation

## 6. Deployment topology (year 1)

| Environment | Purpose |
|-------------|---------|
| Global control plane | Signup, billing webhooks, tenant->region registry (minimal PII) |
| Regional stack (x N) | App + DB + search + queue + storage |
| Dev / Test / Prod | Per region or shared non-prod with synthetic tenants |

## 7. Observability

- Structured logs with `tenant_id`, `user_id`, `trace_id`
- Metrics: API latency, queue lag, flow failures, ACL denials
- **No** cross-tenant log aggregation without redaction policy

## 8. Questions for ServiceNow architects

- How do they separate **transaction** vs **reporting** vs **search** consistency?
- Recommended pattern for **package install** without full instance clone?
- Typical failure modes when **scoped app** crosses into global tables?

---

# Data, metadata, and security model

## 1. Storage strategy (hybrid - recommended)

| Layer | Content | Physical form |
|-------|---------|---------------|
| Platform catalog | Table/column/ACL/flow/form definitions | Relational metadata tables |
| First-party apps | Incident, user, org, … | Relational tables + migrations |
| Customer extensions | Custom fields/tables | Extension JSONB and/or EAV; indexed fields in search |
| Audit | Field history | Append-only audit tables or event log |
| Attachments | Files | Object store keys in DB row |

**Expert validation:** Is hybrid acceptable vs full EAV like ServiceNow?

## 2. Standard columns (every business table)

| Column | Purpose |
|--------|---------|
| `id` | UUID primary key (sys_id equivalent) |
| `organization_id` | Tenant isolation |
| `created_at`, `created_by` | Audit |
| `updated_at`, `updated_by` | Audit |
| `sys_class_name` / `table_id` | Optional CMDB-style class (later) |
| `active` | Soft delete / retire |

## 3. Metadata catalog (minimum entities)

- `meta_table`, `meta_column`, `meta_choice`  
- `meta_reference` (column -> target table)  
- `meta_index` (performance)  
- `meta_form`, `meta_form_section`, `meta_list`  
- `security_acl` (resource, op, roles, condition script/query)  
- `security_role`, `security_group`, memberships  
- `app_package`, `app_version`, `app_installation`  
- `flow_definition`, `flow_instance`, `flow_task`  
- `business_rule`  

## 4. ACL model (normative)

**Resource types:** `table`, `field`, `ui_action`, `flow`, `report`, `api_endpoint`

**Operations:** `create`, `read`, `write`, `delete`, `execute`

**Grantee:** role, group, or conditional script (phase 2)

**Row condition:** encoded query evaluated against current row (read/write/delete)

**Evaluation:**

1. Deny rules first (if any match -> deny)  
2. Require allow for operation (default deny)  
3. Row ACLs merged into SQL WHERE for list/read  

## 5. Scoped applications

Each app has:

- `scope_prefix` (e.g. `x_acme_itsm`)  
- Owned tables default: only that scope's ACLs apply  
- **Cross-scope privilege:** explicit ACL on target table (e.g. read `core.user`)

**Upgrade:** App package version N->N+1 runs migration scripts; customer overrides in separate layer (customizations) - ask experts how SN handles "customer override vs vendor upgrade".

## 6. Import set pattern

```text
import_set_run
  -> staging_table (raw columns)
  -> transform_map (field map + optional script)
  -> target_table (upsert key)
  -> import_log (errors per row)
```

## 7. CMDB-ready relationships (when needed)

```text
cmdb_ci (base row + class)
cmdb_rel_type (metadata: allowed parent/child classes)
cmdb_rel_ci (parent_id, child_id, rel_type_id)
```

Impact analysis: recursive query or materialized paths (phase 2).

## 8. Data retention & GDPR

- Tenant export (JSON/CSV bundle)  
- Tenant delete workflow (cooling period)  
- Legal hold flag on records (phase 2)  

## 9. Meeting checklist - security

- [ ] Confirm default-deny ACL model matches SN expectations  
- [ ] Field-level security on API and export  
- [ ] Break-glass admin auditing  
- [ ] Secrets never in business tables

---

# Multi-tenancy, billing, and data residency

## 1. Tenancy models (product SKUs)

| SKU | Isolation | Typical buyer | Ops cost |
|-----|-----------|---------------|----------|
| **Shared multi-tenant** | Row-level `organization_id` | SMB, mid-market | Low |
| **Dedicated database** | Same app, separate DB | Enterprise | Medium |
| **Dedicated instance** | Separate deploy + DB | Regulated / large enterprise | High |

**Year 1 recommendation:** Ship **shared MT in one region** + design hooks for dedicated DB; automate dedicated instance in year 2.

## 2. Tenant context (every request)

Required context:

- `organization_id`  
- `data_region_id`  
- `user_id` + roles/groups  
- `app_scope` (when in scoped app)  
- `entitlement_snapshot` (cache)

Middleware rejects requests missing valid tenant binding.

## 3. Regional data plane

```text
Control plane (global, minimal PII)
  tenant registry: id -> region, plan, status
  billing webhooks

Data plane (per region: EU, US, IN, …)
  application clusters
  PostgreSQL (tenant data)
  object storage
  search index
  job workers
```

**Signup:** Customer selects region (or inferred from billing country); **immutable** unless migration project.

## 4. Data residency checklist (contract + architecture)

| Data type | Residency requirement |
|-----------|------------------------|
| Primary business records | Same region as contract |
| Attachments | Same region bucket |
| Backups | Document if replica region used |
| Search index | Co-locate; disclose replicas |
| Application logs | Redact PII; region policy |
| Support access | EU-only staff for EU tenants (process) |
| Subprocessors | DPA appendix (email, payment, CDN) |

## 5. Billing architecture

```text
Stripe (or equivalent)
  ↔ billing_account ↔ organization_id
Entitlements service
  plan -> modules, max_users, max_api, features
Usage meter
  events: api_call, storage_gb, flow_run, import_row
Enforcement
  API gateway + runtime checks (hard limits)
```

### Entitlement examples

| Key | Type | Enforcement point |
|-----|------|-------------------|
| `module.itsm` | boolean | Route + menu + API namespace |
| `seats.max` | int | User create / login |
| `api.rpm` | int | Gateway |
| `storage.max_gb` | int | Attachment upload |
| `sso.enabled` | boolean | IdP config UI |

## 6. Trial & lifecycle

| State | Behavior |
|-------|----------|
| Trial | 14-30 days; limited seats/modules |
| Active | Full entitlements |
| Past due | Grace read-only |
| Suspended | Block login; retain data X days |
| Churned | Export offered; delete after retention |

## 7. ServiceNow expert questions (tenancy & commercial)

1. How do SN partners model **instance fee vs user fee** for MSPs?  
2. Common enterprise objections on **shared instance**-what mitigations sell?  
3. When is **domain separation** inside one instance not enough?  
4. Experience with **cross-region** sandbox clones for dev/test?

## 8. ADR drafts to decide in meeting

| ADR | Options |
|-----|---------|
| ADR-T1 | MT only vs MT + dedicated DB in v1 |
| ADR-T2 | Single region launch vs multi-region day 1 |
| ADR-T3 | Billing: seats only vs seats + usage |
| ADR-T4 | Support access: break-glass with ticket vs standing access |

---

# Module rollout roadmap (platform-first)

**Dependency rule:** No module ships without using platform ACL, metadata UI, audit, and (where applicable) workflow.

## Phase 0 - SaaS shell (8-12 weeks)

- Organization signup, admin user  
- Tenant context middleware  
- Basic roles (admin, user)  
- Audit log (record level)  
- REST health + org settings  

**Exit criteria:** Two synthetic tenants; no cross-tenant data leak in test suite.

---

## Phase 1 - Platform kernel (12-16 weeks)

- Metadata: tables, columns, choices, references  
- ACL engine (table + field + row)  
- List + form runtime from metadata  
- Studio UI (minimal)  
- App package import/export v0  

**Exit criteria:** Custom table created in studio -> list/form -> API CRUD with ACLs.

---

## Phase 2 - Automation (8-12 weeks)

- Business rules (before/after)  
- Email + in-app notifications  
- Flow MVP: states, approvals, timers  
- SLA clock (business schedule basic)  

**Exit criteria:** Approval flow on custom table without custom code deploy.

---

## Phase 3 - ITSM: Incident (10-14 weeks)

- Tables: incident, assignment group, service (optional lite)  
- States, priorities, categories  
- Assignment + work notes  
- Incident flow (resolve/close)  
- Related lists (user, CI lite optional)  

**Exit criteria:** ITIL-ish incident lifecycle demo end-to-end.

---

## Phase 4 - Service management expansion

| Module | Depends on | Notes |
|--------|------------|-------|
| Knowledge | Incident | KB articles, link from incident |
| Service catalog | Flow, variables | Request + fulfillment tasks |
| Change | Flow, approvals | CAB pattern |
| Problem | Incident | Known error linking |

---

## Phase 5 - CMDB lite

- CI classes (server, app, service)  
- Relationships (depends on / runs on)  
- Link incident -> CI  
- **Defer** full Discovery  

---

## Phase 6 - Line-of-business apps

- CRM app package (accounts, opportunities) - **separate from Teachearnest CRM repo strategy**  
- HR case / onboarding  
- Custom apps by partners  

---

## Parallel tracks (non-functional)

| Track | When |
|-------|------|
| Search index | After phase 1 |
| Import sets | Phase 2-3 |
| Regional second stack | After first paying enterprise EU ask |
| Dedicated DB automation | Enterprise pipeline |
| SOC2 / ISO roadmap | After phase 2 |

---

## Module delivery template (repeat per app)

1. Data model + choices  
2. ACL + roles matrix doc  
3. Forms, lists, related lists  
4. Flows + notifications  
5. Reports/dashboards (minimal)  
6. API namespace documentation  
7. App package version + upgrade notes  
8. UAT script  

---

## Expert review ask

Validate **phase order**: Is Incident before Catalog correct for MSPs? Is CMDB lite required before Change?

---

# Workshop questions for ServiceNow experts

Please add brief answers or references during/after the session.

---

## Platform & instance model

1. What do customers regret **not** designing early at instance/scope level?  
2. When should we offer **dedicated instance** vs **strong multi-tenant** only?  
3. How do you handle **customization debt** before vendor upgrades?  
4. What is the minimum **clone/sandbox** capability enterprises expect?

---

## Metadata & studio

5. Table naming and **scope prefix**-rules you enforce in implementations?  
6. **Dictionary override** vs **customer field**-how to merge on upgrade?  
7. Worst failures from **client scripts**-should we defer client-side logic entirely at first?  
8. How important is **update set**-style preview/diff before prod promote?

---

## ACLs & security

9. Typical **row-level security** patterns for incidents (assignment group, company)?  
10. Do field ACLs apply to **API, reports, and export** in all SN projects-or gaps?  
11. **Cross-scope** access: top 3 tables global apps always need read access to?  
12. Break-glass **admin**-audit patterns that satisfy auditors?

---

## Workflows & SLAs

13. Minimum viable **approval** feature set for Change advisory board?  
14. SLA **pause** conditions-must-have for incident SLA in v1?  
15. Flow vs **Workflow** legacy-what would you greenfield today?  
16. Idempotency patterns for email notifications from flows?

---

## Integration & data

17. **Import set** vs direct API-when do SN architects mandate staging?  
18. MID Server equivalent-when is outbound-only API not enough?  
19. Event management-do ITSM implementations rely on EMS for integrations?

---

## CMDB

20. Can ITSM go live **without** CMDB for SMB? What breaks in week 1?  
21. Minimum CI classes for **impact** on incidents?  
22. Relationship types you always model day one?

---

## SaaS & residency

23. Enterprise **DPA** asks that surprise new SaaS vendors?  
24. **Data residency**-is logical region enough or do buyers require dedicated DB?  
25. Billing: **per instance + per user**-common SKUs in partner deals?

---

## Our plan sanity check

26. Biggest **red flag** in our phased roadmap (doc 06)?  
27. Capabilities we marked optional that are **actually table stakes** for ITSM sales?  
28. What would **differentiate** us without copying ServiceNow UI complexity?

---

## Parking lot (capture live)

| # | Question | Owner | Answer by |
|---|----------|-------|-----------|
| 1 | | | |
| 2 | | | |

---

# Decisions, risks, and assumptions log

**Meeting date:** _______________  
**Facilitator:** _______________  
**Attendees:** _______________

---

## Decisions (ADR-lite)

| ID | Decision | Rationale | Date | Owner |
|----|----------|-----------|------|-------|
| D-001 | | | | |
| D-002 | | | | |
| D-003 | | | | |

---

## Assumptions (validate with experts)

| ID | Assumption | Validated? | Notes |
|----|------------|------------|-------|
| A-001 | Hybrid DB (relational + JSONB extensions) is sufficient for PaaS | ☐ | |
| A-002 | Incident app can launch without full CMDB | ☐ | |
| A-003 | Multi-tenant single region OK for first 12 months | ☐ | |
| A-004 | Flow MVP without visual designer is acceptable internally | ☐ | |
| A-005 | Teachearnest CRM remains separate product; patterns may be reused | ☐ | |

---

## Risks

| ID | Risk | Impact | Likelihood | Mitigation |
|----|------|--------|------------|------------|
| R-001 | ACL engine wrong -> security incident | High | Med | External review; pen test |
| R-002 | Upgrade merges break customer studio | High | Med | Package versioning; diff tool |
| R-003 | Scope creep vs ServiceNow parity | Med | High | Parity matrix W column |
| R-004 | CRM and platform compete for same team | Med | Med | Separate backlog/repo |
| R-005 | Regional compliance blocks first enterprise deal | High | Low | Early legal review |

---

## Open questions (post-meeting)

| ID | Question | Assigned | Due |
|----|----------|----------|-----|
| Q-001 | | | |
| Q-002 | | | |

---

## Action items

| ID | Action | Owner | Due |
|----|--------|-------|-----|
| ACT-001 | Update parity matrix v1.1 with expert marks | | |
| ACT-002 | Draft ADR tenancy + region | | |
| ACT-003 | 90-day platform kernel backlog | | |

---

## Expert quotes / warnings (verbatim)

> 

>
