# Portal builder (Employee Center phase 2)

Admin-configurable Employee Center pages. Public portal concepts only — not a ServiceNow clone.

**Principle:** configuration in the `ECENT` package (pages, sections, access). Prefer package versions over hard-coded React layouts. Thin UI reads the layout API.

**Out of scope until named:** custom React widgets upload, Stripe, SAML.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| PB-1 | Pages & sections | `Portal page` + `Portal section` tables; seed Home + My HR; `/api/portal/layout`; Employee Center nav/main from config | Admin can hide/reorder sections via records; employees see the result |
| PB-2 | Aside chrome | Configurable side widgets (requests, approvals, notifications) as section kinds or page chrome | Aside is data-driven |
| PB-3 | Admin builder UI | Dedicated `/admin/portal` list/edit (still records underneath) | Admin edits without raw table forms |
| PB-4 | Role / audience | Show page or section by role or group | Different employees see different pages |
| PB-5 | Visual designer | Drag-drop order + live preview | Non-table UX for builders |

**First proceed:** **PB-1**. Next named: **PB-2 / PB-3**.

---

## Status

| Slice | Status |
| --- | --- |
| PB-1 Pages & sections | Done (ECENT v2 + `/api/portal/layout`) |
| PB-2 Aside chrome | Done (ECENT v3 kinds Requests / Approvals / Notifications) |
| PB-3 Admin builder UI | Done (`/admin/portal`) |
| PB-4 Role / audience | Done (ECENT v4 `Audience role` / `Audience group`) |
| PB-5 Visual designer | Done (drag-drop order + live preview on `/admin/portal`) |

---

## Section kinds

| Kind | Renders |
| --- | --- |
| Topics | Browse-by-topic tiles (catalog topics) |
| Catalog | Catalog tiles (untopic / search / topic drill-in stays in UI) |
| Knowledge | Published HR knowledge matches |
| My HR | Profile / cases / letters summary |
| Announcement | Title + body text |
| Requests | Aside: my requests |
| Approvals | Aside: pending approvals |
| Notifications | Aside: recent notifications |

---

## How we ship

1. New `ECENT` package version.  
2. Seed default pages on install/upgrade (fill-missing).  
3. Employee Center falls back to the previous hard-coded layout if ECENT is not installed.  
4. Live proof: `check-pb1-portal.ps1` / `check-pb2-pb3-portal.ps1` / `check-pb4-audience.ps1` / `check-pb5-visual.ps1` against https://localhost:5173.  
5. No commit unless asked.

### PB-4 notes

- Blank audience = everyone. Otherwise page/section requires matching role and/or group membership.
- `/api/portal/layout` filters for the signed-in person; `/admin/portal` still lists all config.

### PB-5 notes

- Drag pages/sections (or Up/Down) to rewrite `sort_order` without raw table forms.
- Live preview pane shows nav, main sections, and aside widgets for the selected page.
