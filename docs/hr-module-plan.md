# HR module plan

Kernel slices 1–7 are done. This plan deepens **HR Service Delivery (HRSD)** so a new company gets most HR processes out of the box, then customizes with Studio, catalog, flows, access, and update sets.

**Principle:** ship configuration in the `HRSD` package (tables, catalog, flows, templates, groups, knowledge). Prefer package versions over new Java per feature. Legacy `/api/hr` stays only for old instances; new work uses dictionary tables + record API + Employee Center.

**Out of scope until asked:** Stripe, full SAML. Payroll and e-sign are Phase 6 programs — see [payroll-plan.md](payroll-plan.md) and [esign-plan.md](esign-plan.md). Client scripts (parity B8 / CS-1) shipped separately.

One slice at a time. Say **proceed**, that slice is built, then we stop.

---

## Already shipped (baseline)

| Area | Today |
| --- | --- |
| HR case (HRC) | Centers, confidential ER, ACLs, notify + 2-day SLA |
| Centers + groups | General, Payroll, Employee relations |
| Catalog | 4 HR items → request + fulfillment |
| Profile + job history | EMP + JOB |
| Lifecycle | Hire, Transfer, Leave, Offboarding (flows create tasks + update profile/history) |
| Onboarding | Parent case + 4 child tasks (manual / API) |
| Letters | 3 templates + generate document on case |
| UI | Employee Center (`/portal`), HR app (`/apps/hrsd`), generic lists/forms |
| Roles | ADMIN, EMPLOYEE, HR_AGENT |

---

## Delivery shape

```text
OOTB package (HRSD v5+)     Customer later (no platform code)
─────────────────────────   ──────────────────────────────────
More catalog items          Add/edit items, questions, groups
Richer lifecycle journeys   Clone/edit flows in Studio
HR knowledge topics         Author articles; portal topics
Agent case queues           Filters, assignment, ACLs
Letter pack + approvals     New templates; approval flows
Portal HR topics            Branding, topic layout
```

---

## Phases and slices

### Phase 1 — Employee experience (portal-first)

| Order | Slice | What | Why | Done when |
| --- | --- | --- | --- | --- |
| HR-1 | HR topics on Employee Center | Topic groups for Benefits, Payroll, Life events, Workplace; each topic lists the right catalog items | Employees find services without hunting | Topics visible on `/portal`; items filter by topic |
| HR-2 | Catalog depth | Expand OOTB items (e.g. address change, bank details request, leave request, name change, equipment return) with clear questions and assignment groups | Cover common asks without custom build | ≥10 HR catalog items install with HRSD; each creates fulfillment to the right group |
| HR-3 | My HR profile & cases | Employee can open own profile, job history, open HR cases, and requests from portal (finish Partial US-13/14 style gaps on package path) | One place for “my HR” | Employee role only sees own rows; HR_AGENT sees assigned/group work |

### Phase 2 — HR agent workbench

| Order | Slice | What | Why | Done when |
| --- | --- | --- | --- | --- |
| HR-4 | HR Agent home | Dedicated `/apps/hrsd` agent view: open cases by center, unassigned, SLA breach, my work | Agents need queues, not only generic tables | HR_AGENT lands on queues; ADMIN still has full Studio/Admin |
| HR-5 | Case playbook fields | OOTB form sections: intake, resolution, confidential flag, linked lifecycle/request | Consistent handling | Form/list layouts ship in package; agents use them |
| HR-6 | HR knowledge | HR knowledge table + 8–12 starter articles; portal search/link from topics | Deflect simple questions | Articles install with package; employee can read published ones |

### Phase 3 — Lifecycle & journeys (OOTB)

| Order | Slice | What | Why | Done when |
| --- | --- | --- | --- | --- |
| HR-7 | Hire journey pack | OOTB hire checklist templates (IT access, payroll, facilities, manager tasks) as child cases/tasks from lifecycle Hire | Real onboarding without designing from zero | Creating Hire lifecycle spawns the full checklist |
| HR-8 | Transfer / Leave / Offboarding packs | Same pattern for the other three events with sensible default tasks | Completeness | Each lifecycle type has a documented task set |
| HR-9 | Lifecycle from catalog | Catalog items that create a lifecycle event (e.g. “Request leave”) with approval where needed | Employees start journeys themselves | Item → approval (optional) → lifecycle → tasks |

### Phase 4 — Documents & compliance

| Order | Slice | What | Why | Done when |
| --- | --- | --- | --- | --- |
| HR-10 | Letter pack | More templates (relieving, salary structure summary, NOC-style where generic); generate from case or profile | Common HR docs OOTB | Templates seed on install/upgrade |
| HR-11 | Letter approval | Flow: generate draft → manager/HR approve → mark issued | Control before release | Approval record + status on generated document |
| HR-12 | PDF export (simple) | Download generated letter as PDF or print-ready HTML | Usable attachment | Employee/agent can download from case |

### Phase 5 — Configurability (no lock-in)

| Order | Slice | What | Why | Done when |
| --- | --- | --- | --- | --- |
| HR-13 | Documented extension points | How-to: add catalog item, change assignment group, edit flow, add template via Studio/update set | “Later users customize themselves” | Short `docs/hr-customize.md` + one worked example |
| HR-14 | Retire dual path | Prefer package HR case for desk_live; document legacy `/api/hr` as read-only/compat | One model | New features only on package path |

---

## Phase 6 — Advanced platforms (requested; separate programs)

These are **not** part of HR-1–HR-14 day-one OOTB. Each is its own multi-slice program after the employee/agent/lifecycle/docs pack is solid.

| Program | Goal | First slices (when started) |
| --- | --- | --- |
| **Payroll engine** | Rules-based pay runs, payslips, tax hooks — not a full statutory suite on day one | Pay period + earnings/deduction definitions; generate payslip records; export CSV; later country packs |
| **HRIS connectors** | Sync people/org from external HRIS | Connector definition (API key auth); inbound person/job import map; scheduled pull; conflict log — Workday/SAP/SF as named adapters later |
| **E-sign vendors** | Send letter/packet for signature | Provider interface + one stub/provider; letter status Signed; webhook/callback — DocuSign/Adobe as adapters later |
| **Visual Journey Designer** | Drag-drop lifecycle graphs over existing flows/tasks | Read-only journey canvas from lifecycle pack; then edit graph → package flow/task definitions |

**Order when this phase opens:** HRIS connectors (feeds payroll & journeys) → Journey Designer (uses tasks you already have) → E-sign (letters) → Payroll engine (needs clean person/job data).

---

## Status

| Slice | Status |
| --- | --- |
| HR-1 Employee Center topics | Done (HRSD v5 topics + portal browse) |
| HR-2 Catalog depth | Done (HRSD v6 — 12 themed items with questions) |
| HR-3 My HR profile & cases | Done (portal My HR: profile, history, cases, letters) |
| HR-4 HR Agent home | Done (/apps/hrsd queues: my work, unassigned, center, SLA) |
| HR-5 Case playbook fields | Done (HRSD v8 intake/links/resolution form + list) |
| HR-6 HR knowledge | Done (HRSD v10 table + 12 articles; portal topic/search) |
| HR-7 Hire journey pack | Done (HRSD v11 — 9 checklist tasks from Hire lifecycle) |
| HR-8 Transfer / Leave / Offboarding packs | Done (HRSD v12 journey checklists) |
| HR-9 Lifecycle from catalog | Done (Start leave/transfer/offboarding → Lifecycle + leave approval) |
| HR-10 Letter pack | Done (6 templates, fill-missing on upgrade) |
| HR-11 Letter approval | Done (Draft → Approver → Issued) |
| HR-12 PDF / print | Done (print-ready HTML + Print on HRSD / My HR) |
| HR-13 Extension docs | Done (`docs/hr-customize.md`) |
| HR-14 Retire dual path | Done (`docs/hr-legacy-api.md` — package path preferred) |
| Phase 6 — HRIS connectors | Done — see [hris-connectors-plan.md](hris-connectors-plan.md) (**HRC-1…HRC-4**) |
| Phase 6 — Journey Designer | Done — see [journey-designer-plan.md](journey-designer-plan.md) (**JD-1…JD-4**) |
| Phase 6 — E-sign | Done through ES-3 — see [esign-plan.md](esign-plan.md) (**ES-1…ES-3** Done) |
| Phase 6 — Payroll | Done through PAY-3 — see [payroll-plan.md](payroll-plan.md) (**PAY-1…PAY-3** Done) |

---

## How we ship each slice

1. Prefer **new `HRSD` package version** (tables/fields/forms/lists/catalog/flows/knowledge/templates).  
2. Seed data on install/upgrade (centers, groups, articles, templates).  
3. Thin UI only when generic table/portal is not enough (agent home, topics).  
4. Test: `HrsdFlowTest` / new `Hr*FlowTest` + `check-hr-*.ps1` against https://localhost:5173.  
5. Manual test steps in the reply every time.  
6. No commit unless asked.

---

## Suggested start

**First proceed:** **HR-1** (Employee Center HR topics) — highest visibility for “HR out of the box,” builds on existing catalog, unlocks HR-2/HR-3.

---

## Success bar for “most HR OOTB”

A fresh company with HRSD installed can:

1. Employees request common HR services from themed portal topics.  
2. HR agents work cases from queues by center and SLA.  
3. Hire/transfer/leave/offboarding create standard task packs.  
4. Letters generate from templates with optional approval.  
5. Admins change catalog, flows, and templates without waiting for a platform release.
