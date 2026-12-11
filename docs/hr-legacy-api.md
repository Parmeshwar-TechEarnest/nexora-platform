# Legacy HR API (`/api/hr`)

## Status

**Compat / read-only for new work.** New features ship on the **HRSD package** path only:

- Tables: HR case, Employee profile, Lifecycle event, Generated document, HR knowledge, …
- Record API: `/api/tables/{id}/records`
- Catalog: `/api/catalog/...`
- Employee Center portal + `/apps/hrsd`

`desk_live` and new instances should use package HR cases and catalog items, not `/api/hr` for product development.

## What remains

`HrPortalController` under `/api/hr` still serves older clients that call services, cases, notes, and onboarding helpers. Do **not** extend it for journeys, letters, knowledge, or catalog depth.

| Prefer | Avoid for new work |
| --- | --- |
| Package HR case + catalog submit | `POST /api/hr/cases` |
| Lifecycle event + flows | Ad-hoc `/api/hr/onboarding` only |
| Document template + generate + print HTML | New letter endpoints on `/api/hr` |

## When to touch `/api/hr`

- Bugfixes that keep an already-deployed legacy client working.
- Explicit deprecation / redirect work when a named slice asks for it.

Otherwise leave the controller alone.
