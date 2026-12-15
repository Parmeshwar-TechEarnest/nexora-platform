# Journey Designer (HR Phase 6 — program 2)

Visual view (and later edit) of lifecycle journey graphs built on existing flows and checklist tasks. Public concepts only.

**Principle:** read journeys from installed `BehaviorDefinition` flows on **Lifecycle event**. Prefer package flows over new Java for step content. Thin UI draws a canvas from the API.

**Order in Phase 6:** HRIS connectors → **Journey Designer** → E-sign → Payroll engine.

**Out of scope until named:** full drag-drop editor that writes packages, BPMN import, ServiceNow Flow Designer clone.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| JD-1 | Read-only canvas | List lifecycle journeys; draw start → steps → end from flow JSON | Admin/agent opens Hire/Leave/… graph |
| JD-2 | Live run overlay | Optional: show a Lifecycle event’s flow run progress on the same graph | Agent sees which step is waiting |
| JD-3 | Edit graph → steps | Reorder/add TASK/APPROVAL/SET in UI; save back to behavior definition | Changing Leave adds a task without raw JSON |
| JD-4 | Package export | Capture journey edits into update set / package flow | Promote designer changes |

**First proceed:** **JD-1**.

---

## Status

| Slice | Status |
| --- | --- |
| JD-1 Read-only canvas | Done |
| JD-2 Live run overlay | Done (`GET /api/journeys/{id}/runs`, `GET /api/journeys/runs/{runId}`) |
| JD-3 Edit graph → steps | Done (`PUT /api/journeys/{id}/steps`) |
| JD-4 Package export | Done (`POST /api/journeys/{id}/export`) |

---

## Canvas nodes (JD-1)

| Step action | Node label |
| --- | --- |
| APPROVAL | Ask {approver field} |
| TASK | Task: {short description} → {group} |
| SET / field assign | Set {field} |
| NOTIFY | Notify |
| Other | Step action name |

---

## How we ship

1. API `GET /api/journeys` (lifecycle flows only).  
2. Admin page `/admin/journeys`.  
3. Live proof: `check-jd1-journeys.ps1` / `check-jd2-run-overlay.ps1` / `check-jd3-edit-steps.ps1` / `check-jd4-export.ps1` against https://localhost:5173.  
4. No commit unless asked.

### JD-2 notes

- `GET /api/journeys/{journeyId}/runs` lists flow runs for that journey.
- `GET /api/journeys/runs/{runId}` returns step states: `DONE` / `WAITING` / `ACTIVE` / `PENDING`.
- Designer **Live run** dropdown overlays state on the canvas.

### JD-3 notes

- `PUT /api/journeys/{journeyId}/steps` replaces flow steps on the behavior definition (ADMIN).
- Supported actions: APPROVAL, TASK, SET, NOTIFY.
- Designer **Edit steps** adds/reorders/removes nodes without raw JSON.

### JD-4 notes

- `POST /api/journeys/{journeyId}/export` captures the journey flow into an update set as a `FLOW` change (creates a set or appends/replaces on an existing one).
- Designer **Export to update set** promotes the current Leave/Hire/… definition without a full instance capture.
