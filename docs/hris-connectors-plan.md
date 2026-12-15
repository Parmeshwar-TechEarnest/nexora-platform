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

**First proceed:** **HRC-1**. Next: **HRC-2**.

---

## Status

| Slice | Status |
| --- | --- |
| HRC-1 Connector + inbound map | Done (HRIS v1 + `/api/hris/connectors/{id}/inbound`) |
| HRC-2 Scheduled pull | Done (HRIS v2 sync run + `/pull` + job action `HRIS_PULL`) |
| HRC-3 Conflict workspace | Done (`GET /api/hris/conflicts`, `POST .../resolve`, `/apps/hris`) |
| HRC-4 Named adapters | Done (HRIS v3 + Workday/SAP/SF shells, `GET /api/hris/adapters`) |

---

## Auth

Callers authenticate with an instance **API key** (`X-Platform-Api-Key`), same as other integration endpoints. The key’s user must be able to administer people (typically ADMIN).

---

## How we ship

1. New `HRIS` package version.  
2. Seed one Stub connector + default field maps on install.  
3. Live proof: `check-hrc1-inbound.ps1` / `check-hrc2-pull.ps1` / `check-hrc3-conflicts.ps1` / `check-hrc4-adapters.ps1` against https://localhost:5173.  
4. No commit unless asked.

### HRC-2 notes

- `POST /api/hris/connectors/{id}/pull` creates an **HRIS sync run** and upserts people from Base URL JSON `{ "people": [ { "externalId", "values" } ] }`.
- Stub with blank Base URL uses a built-in sample person.
- Scheduled jobs action **`HRIS_PULL`** with `actionDetail` = connector UUID.

### HRC-3 notes

- `GET /api/hris/conflicts` lists **Open** conflicts.
- `POST /api/hris/conflicts/{id}/resolve` with `{ "decision": "KEEP_LOCAL" | "TAKE_INBOUND" }`.
- Keep local marks Resolved. Take inbound applies Person/Profile field or links an existing person when create failed on email clash.
- UI: `/apps/hris`.

### HRC-4 notes

- Providers: Stub, Workday, SAP, SuccessFactors (adapter shells; OAuth not wired).
- Connector auth fields: Client id, Client secret, Tenant (required for named providers).
- `GET /api/hris/adapters` returns auth fields + sample payload shape per provider.
- Blank Base URL on a named provider runs the sample person after auth checks; Base URL uses vendor parse + shell auth headers.
