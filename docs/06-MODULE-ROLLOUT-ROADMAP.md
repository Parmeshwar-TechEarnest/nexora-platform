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
