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
