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
