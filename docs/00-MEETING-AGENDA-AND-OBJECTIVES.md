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
