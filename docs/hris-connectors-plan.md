# HRIS connectors (HR Phase 6 — program 1)

Sync people and job data from an external HRIS into the instance. Public concepts only.

**Principle:** configuration in the `HRIS` package; inbound over instance API keys; named vendor adapters later (Workday / SAP / SuccessFactors). Prefer package tables + a thin sync service over one-off scripts.

**Order in Phase 6:** HRIS connectors → Journey Designer → E-sign → Payroll engine.

**Out of scope until named:** full vendor OAuth, bi-directional write-back, payroll feeds.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| HRC-1 | Connector + inbound map | Connector, field map, person link, conflict log; `POST .../inbound` upserts Person + Employee profile | Stub push creates/updates a person without collisions; conflicts are logged |
| HRC-2 | Scheduled pull | Job schedule action pulls from connector Base URL (stub HTTP JSON) | Nightly/manual run creates a sync run row |
| HRC-3 | Conflict workspace | Admin UI to resolve Open conflicts (keep local / take inbound) | Agent can clear conflicts without raw tables |
| HRC-4 | Named adapters | Workday / SAP / SF adapter shells (auth + sample payload shape) | At least one named provider beyond Stub |

**First proceed:** **HRC-1**.

---

## Status

| Slice | Status |
| --- | --- |
| HRC-1 Connector + inbound map | Done (HRIS v1 + `/api/hris/connectors/{id}/inbound`) |
| HRC-2 … HRC-4 | Planned |

---

## Auth

Callers authenticate with an instance **API key** (`X-Platform-Api-Key`), same as other integration endpoints. The key’s user must be able to administer people (typically ADMIN).

---

## How we ship

1. New `HRIS` package version.  
2. Seed one Stub connector + default field maps on install.  
3. Live proof: `check-hrc1-inbound.ps1` against https://localhost:5173.  
4. No commit unless asked.
