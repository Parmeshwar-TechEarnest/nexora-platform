# Platform parity plan (ServiceNow-like capability)

Goal: Nexora should **operate like a full enterprise work platform** for the same *job* a ServiceNow system administrator does — dictionary, access, lists/forms, tasks, catalog, knowledge, automation, CMDB, security hardening, imports, update sets, portal — **without** copying ServiceNow branding, proprietary APIs, or exam content.

Public platform concepts only. One named slice at a time. Say the slice id (e.g. `CAT-2`), that slice is built, then we stop. No commit unless asked.

**Locked until named:** Stripe, full SAML / enterprise IdP SSO.

---

## Principles

1. **Config over code** — Prefer package tables + Studio/Admin UIs over hard-coded React screens.
2. **Same engine everywhere** — Dictionary, ACL, UI policies, flows, notifications, SLAs, update sets apply to every business table.
3. **Ship proof** — Each slice ends with a live check script (or API proof) against the running stack.
4. **Depth over renaming** — Thin “installed” packages (ITSM, CMDB, etc.) get real operator workflows, not extra empty tables.
5. **Independent product** — Names: Nexora, Studio, Work, Admin, Employee Center, Flow builder, Agent, Security posture. Not ServiceNow product names in the UI.

---

## Baseline already shipped (do not rebuild)

| Area | Status |
| --- | --- |
| Multi-company instances (dev / UAT / prod), subscription, packages | Done |
| Dictionary, forms, lists, choices, references | Done |
| ACL (table / field / row), UI policies, business rules | Done |
| Client scripts (CS-1 safer subset) | Done |
| Flows, approvals, notifications, SLA | Flow engine and FLOW-1…FLOW-4 done; FLOW-5 designer polish pending |
| Service catalog (basic request path) | Done |
| Update sets | Done |
| Import sets (stage → map → run) | Done |
| Search, scheduled jobs, plan limits, dedicated DB option | Done |
| MFA, API keys | Done |
| Reports (basic) | Done |
| Employee Center + portal builder PB-1…PB-5 | Done |
| HR depth (HR-*, HRC, JD, PAY, ES) | Done as prior programs |
| Seed packages: ITSM, CMDB, ITAM, ITOM, CSM, SecOps, GRC risk | Installed as first slices (thin) |

---

## Gap map → programs

| Platform job (ServiceNow-like) | Gap in Nexora | Program |
| --- | --- | --- |
| Unified navigation / workspaces / branding | Split shells exist; no instance theme, favorites, global search chrome, workspace home | **NAV** |
| Lists: filters, tags, personalization | Filters exist; tags, sticky prefs, multi-level filter UI thin | **LIST** |
| Forms: templates, advanced layout, related lists polish | Forms exist; templates / save-as / conditional sections thin | **FORM** |
| Task management + visual boards | Task pattern exists; no kanban / swimlane board | **VTB** |
| Dashboards & analytics | One report; no multi-widget dashboard / PA-style tiles | **DASH** |
| Knowledge management | HR knowledge + portal; no full KB / categories / user criteria / publish workflow | **KM** |
| Catalog depth | Items exist; variables, sets, record producers, order guides, catalog UI policies missing/thin | **CAT** |
| Flow / Workflow Studio | Engine exists; visual builder, subflows, catalog/VA triggers incomplete | **FLOW** |
| Virtual Agent | Missing | **VA** |
| Schema / table extension UX | Extension exists in dictionary; CI Class Manager–style UX missing | **SCHEMA** |
| Import / transform depth | Import sets exist; coalesce UX, transform scripts, sticky maps thin | **IMP** |
| CMDB + CSDM-like model | CI + relationship package; no class hierarchy, suggested rels, dependency map, service model | **CMDB** |
| Security Center–like posture | MFA/ACL exist; no hardening dashboard / shared-responsibility checklist | **SEC** |
| Scripting platform | BR + client scripts; no admin-facing script includes / safer server script library | **SCRIPT** |
| Business apps depth (ITSM etc.) | Seed packages thin vs real incident→problem→change→CI ops | **ITSM** (and later assets/ops) |

---

## Recommended build order

Ship foundation UX and self-service first, then data/security depth, then automation fronts, then CMDB/ITSM depth.

```
Phase A  NAV → LIST → FORM
Phase B  CAT → KM → FLOW
Phase C  DASH → VTB → VA
Phase D  SCHEMA → IMP → CMDB
Phase E  SEC → SCRIPT
Phase F  ITSM (then ITAM / ITOM / SecOps depth as named)
```

Dependencies:

- **CAT** before rich **FLOW** catalog triggers and **VA** “request something” topics.
- **SCHEMA** before deep **CMDB** class manager.
- **LIST** + **DASH** share filter/condition model — keep one condition DSL.
- **SEC** can start after ACL/MFA (already Done); no hard block.
- **ITSM** gains most value after **CMDB** relationships and **FLOW** depth.

---

## Program A — Navigation & instance chrome (**NAV**)

| Slice | What | Done when |
| --- | --- | --- |
| NAV-1 | Global app navigator (Work / Admin / Studio / Portal) with searchable menu of tables, modules, favorites | User pins favorites; All-menu finds Catalog, Incidents, People |
| NAV-2 | Instance personalization: logo, primary color, login banner, default home | Company branding shows on login + Work header |
| NAV-3 | Workspace home: role-based landing (agent queue summary, my work, approvals) | Agent and employee see different homes without hard-coded HR-only pages |
| NAV-4 | Global search chrome: one box → records + knowledge + catalog (reuse search engine) | From any Work page, search opens typed results |

**First proceed:** **NAV-1**.

### NAV-1 status

**Done.** Unified All-menu (`navigatorCatalog.ts`) lists Workspaces, Self-Service (Service Catalog), Organization (People), Admin tools, Studio dictionary, and table modules (Incident). Filter matches keywords. Favorites persist across Work/Admin/Studio for the same person. Proof: `backend/check-nav1-navigator.ps1`.

### NAV-2 status

**Done.** Instance branding (`branding.logo.text`, `branding.primary.color`, `branding.login.banner`, `branding.default.home`) via `/api/branding` (public by instance slug + admin PUT). Admin UI `/admin/branding`. Login shows logo/banner/color; Work header logo + CSS primary; post-login home honors `defaultHome`. Proof: `backend/check-nav2-branding.ps1`.

### NAV-3 status

**Done.** `/api/workspace/home` returns persona (`agent` | `employee`), my work, my requests, unassigned queue (agents), approvals, and notifications across task tables — not HR-only. Work `/home` renders different summary panels by persona. Proof: `backend/check-nav3-workspace-home.ps1`.

### NAV-4 status

**Done.** `/api/search` returns typed hits (`RECORD`, `KNOWLEDGE`, `CATALOG`) with `href`. Global search chrome groups navigator + catalog + knowledge + records; arrow-key navigation; catalog opens via `/catalog?item=`. Proof: `backend/check-nav4-global-search.ps1`.

### LIST-1 status

**Done.** Saved list filters support personal + shared (`shared` column). Condition builder saves/reopens filters (e.g. My open incidents with `state is not Closed` + `assigned_to is __me__`). Shared filters visible to other readers; manage = owner or admin. Proof: `backend/check-list1-saved-filters.ps1`.

### LIST-2 status

**Done.** Record tags (`record_tag` / `record_tag_link`) with `/api/tables/{id}/tags` map, add/remove on a row. List shows tag chips + add control; toolbar filters by tag. Proof: `backend/check-list2-tags.ps1`.

### LIST-3 status

**Done.** Personal list columns (`personal_list_layout`) via `/api/tables/{id}/personal-list` (GET/PUT/DELETE). List **Columns** editor: show/hide, reorder, widths; refresh keeps layout; reset restores table default. Proof: `backend/check-list3-columns.ps1`.

### LIST-4 status

**Done.** Filter conditions support AND/OR groups (`or` join; OR within group, AND between groups) shared with reports (`ConditionEvaluator` / `ConditionSql`). List breadcrumb shows AND/OR; builder junction control; saved filters persist `or`. Proof: `backend/check-list4-and-or.ps1`.

### LIST-5 status

**Done.** List Actions: export filtered/selected CSV; bulk assign (`assigned_to`) and bulk add tag via `/api/tables/{id}/records/actions` (selected rows, or all filtered when none selected). Proof: `backend/check-list5-actions.ps1`.

### FORM-1 status

**Done.** Personal form templates (`form_template`) via `/api/tables/{id}/form-templates`. Record form **Apply template…** / **Save as template** (field presets; skips number/journals). Proof: `backend/check-form1-templates.ps1`.

### FORM-2 status

**Done.** Record form workspace tabs from dictionary sections + related lists (+ Attachments / SLA) on one strip; related panels open rows via `?open=`. Proof: `backend/check-form2-tabs.ps1`.

### FORM-3 status

**Done.** Section annotations + field help text; mandatory `*` / reasons; read-only reasons (system / UI policy / client script). Templates skip locked fields; `g_form.setDisplay|setMandatory|setReadOnly` coexist with policies (HIDE / policy READ_ONLY win). Proof: `backend/check-form3-annotations.ps1`.

### FORM-4 status

**Done.** Activity stream as first-class side panel (`ActivityStream`: All / Comments / Work notes / Field history + compose Post). Same `TablePage` path for every task-extending table (COMMENT + WORK_NOTE journals → history). Proof: `backend/check-form4-activity.ps1`.

### CAT-1 status

**Done.** Catalog item variables: TEXT, CHOICE, REFERENCE, BOOLEAN, DATE. Admin `PUT /api/catalogs/items/{id}/variables`; request form collects answers; structured rows in `catalog_request_answer` (+ flattened description). Proof: `backend/check-cat1-variables.ps1`.

### CAT-2 status

**Done.** Reusable variable sets (`catalog_variable_set` + attach via `PUT /api/catalogs/items/{id}/variable-sets`). Item forms merge set + item variables; two items can share one set (e.g. Location). Proof: `backend/check-cat2-variable-sets.ps1`.

### CAT-3 status

**Done.** Record producer on catalog items: `PUT /api/catalogs/items/{id}/producer` maps VARIABLE/CONSTANT/OPENED_FOR/ITEM_NAME/COMMENT/ANSWERS → target Task fields. Submit creates the target row (e.g. Incident) and returns `produced` for open-in-form. Proof: `backend/check-cat3-record-producer.ps1`.

### CAT-4 status

**Done.** Order guides bundle 2+ catalog items with a shared variable set; one submit opens N requests (`POST /api/catalogs/order-guides/{id}/submit`). Catalog page lists guides. Proof: `backend/check-cat4-order-guide.ps1`.

### CAT-5 status

**Done.** Catalog item UI policies and client scripts on variables: `POST/GET /api/catalogs/items/{id}/ui-policies` (HIDE / REQUIRE / READ_ONLY from conditions) and `…/client-scripts` (g_form on variable labels). Request form hides/requires variables live; submit enforces the same. Proof: `backend/check-cat5-variable-ui.ps1`.

### CAT-6 status

**Done.** Catalog admin in Studio (`/studio/catalog`): categories per catalog, item topic/category meta, availability by role or group. Portal list filters unavailable items; empty rules = open to all. Proof: `backend/check-cat6-catalog-admin.ps1`.

**Program CAT complete.**

### KM-1 status

**Done.** Platform knowledge bases with categories and articles owned by a KB (`knowledge_base` / `knowledge_category` / `knowledge_article`). Studio `/studio/knowledge` manages IT and HR (auto-seeded) plus custom KBs. Proof: `backend/check-km1-knowledge-bases.ps1`.

### KM-2 status

**Done.** Article publish workflow `DRAFT → REVIEW → PUBLISHED → RETIRED` with version snapshots on publish; editing a published article returns it to draft. Portal loads `/api/knowledge/published` only. Proof: `backend/check-km2-publish.ps1`.

### KM-3 status

**Done.** Audience by role or group on knowledge bases and articles (`knowledge_audience`). Empty rules = open; otherwise at least one rule must match. Portal `/api/knowledge/published` filters by KB then article audience (admins bypass). Studio `/studio/knowledge` edits both. Proof: `backend/check-km3-audience.ps1`.

### KM-4 status

**Done.** Knowledge search (`GET /api/knowledge/search`) over published, audience-visible articles. Agents attach related articles to task records (`knowledge_task_article` via `/api/knowledge/links`). Task forms show a Knowledge tab when `extendsTask`. Proof: `backend/check-km4-task-knowledge.ps1`.

### KM-5 status

**Done.** View counts and helpful/not feedback per user (`knowledge_article_feedback`). Portal records views on open and accepts feedback; Studio shows a Top articles report (`GET /api/knowledge/top`). Proof: `backend/check-km5-feedback.ps1`.

**Program KM complete.**

### FLOW-1 status

**Done.** Studio `/studio/flows` is a visual builder (trigger → logic → actions) over existing `BehaviorKind.FLOW` definitions. Admin saves approval + notify (and task/set) through `PUT /api/flows` without editing raw records. Proof: `backend/check-flow1-builder.ps1`.

### FLOW-2 status

**Done.** Callable subflows (`when = SUBFLOW`) do not start on record write. A parent flow step `SUBFLOW` expands the shared steps on the same record, including after an approval wait. Studio can save “Notify manager” once and call it from more than one flow. Proof: `backend/check-flow2-subflow.ps1`. Routes `/studio/flow` and `/studio/flows` open the builder.

### FLOW-3 status

**Done.** Triggers include after create/update, catalog submit, schedule, and inbound email (stub `POST /api/flows/inbound-email`). Catalog submit starts Request and Fulfillment flows. The daily job runner starts `SCHEDULE` flows once per UTC day; admin `POST /api/flows/schedule/run` starts them now. Proof: `backend/check-flow3-triggers.ps1`.

### FLOW-4 status

**Done.** Admins can dry-run a saved flow against a readable sample record. The builder shows per-step results without changing records, creating approvals/tasks, or sending notifications. Runtime step failures are stored in the flow error log and shown in the builder. Proof: `backend/check-flow4-dry-run.ps1`.

**Next named:** **FLOW-5**.

---

## Program B — Lists (**LIST**)

| Slice | What | Done when |
| --- | --- | --- |
| LIST-1 | Saved filters (personal + shared) with condition builder UI | User saves “My open incidents”; reopens later |
| LIST-2 | List tags / labels on rows; filter by tag | Tag a task; list filters to that tag |
| LIST-3 | Column personalization persist (show/hide/order/width per person) | Refresh keeps layout |
| LIST-4 | Breadcrumbs + AND/OR groups in filter bar | Complex filter matches report conditions |
| LIST-5 | List actions: assign, add tag, export CSV (complete H2 depth from kernel notes) | Bulk assign + CSV from filtered list |

**First proceed after NAV-1…NAV-2 preferred:** **LIST-1**.

---

## Program C — Forms (**FORM**)

| Slice | What | Done when |
| --- | --- | --- |
| FORM-1 | Form templates (field presets) + “Save as template” | Agent applies “Password reset” template on incident |
| FORM-2 | Form sections / tabs from dictionary; related lists tabs polish | Long forms usable; related lists on dedicated tabs |
| FORM-3 | Form annotations, read-only reasons, mandatory indicators consistent with UI policies | Policy + template + client script coexist without fighting |
| FORM-4 | Activity stream UX (comments, work notes, field history) as first-class panel | Same pattern on every task-extending table |

**First proceed:** **FORM-1**.

---

## Program D — Service catalog depth (**CAT**)

| Slice | What | Done when |
| --- | --- | --- |
| CAT-1 | Catalog item **variables** (string, choice, reference, boolean, date) | Request form collects answers; stored on request |
| CAT-2 | **Variable sets** reusable across items | Two items share “Location” set |
| CAT-3 | **Record producer** → creates a target table row (e.g. Incident) from catalog | Catalog submit opens incident with mapped fields |
| CAT-4 | **Order guide** (multi-item bundle with shared variables) | One guide submits N requests |
| CAT-5 | Catalog UI policies / client scripts on variables | Hide/require variables from conditions |
| CAT-6 | Catalog admin Studio: categories, topics, availability by role/group | Non-dev admin maintains catalog without raw tables |

**First proceed:** **CAT-1**.

---

## Program E — Knowledge (**KM**)

| Slice | What | Done when |
| --- | --- | --- |
| KM-1 | Knowledge base + category tables; articles owned by KB | Multiple KBs (IT / HR) with categories |
| KM-2 | Publish workflow (draft → review → published → retired) + version | Portal only shows published |
| KM-3 | User criteria / audience (role, group) on KB or article | HR KB hidden from contractors if configured |
| KM-4 | Search + related articles on task forms | Agent attaches article to incident |
| KM-5 | Feedback (helpful / not) and view counts | Report shows top articles |

**Program KM complete** (KM-1…KM-5).

---

## Program F — Flow builder depth (**FLOW**)

| Slice | What | Done when |
| --- | --- | --- |
| FLOW-1 | Visual flow builder UI (trigger → actions → logic) over existing engine | Admin builds approval+notify without raw records only |
| FLOW-2 | Subflows callable from flows | Shared “notify manager” subflow reused |
| FLOW-3 | Triggers: record create/update, catalog submit, schedule, inbound email (stub OK) | Catalog submit starts fulfilment flow |
| FLOW-4 | Flow error log + test run with sample record | Builder can dry-run and see step results |
| FLOW-5 | SLA + notification designer polish tied to flow actions | One UI to attach SLA and notice templates |

**Next slice:** **DASH-1** (Dashboard + widget model).

---

## Program G — Dashboards (**DASH**)

| Slice | What | Done when |
| --- | --- | --- |
| DASH-1 | Dashboard + widget model (list, count, chart) | Admin creates “IT queue” dashboard |
| DASH-2 | Widgets bound to saved filters / reports | Counts update when data changes |
| DASH-3 | Role home can embed a dashboard (ties to NAV-3) | Agent lands on dashboard |
| DASH-4 | Scheduled email of dashboard PDF/CSV summary (optional) | Manager gets weekly summary |

**First proceed:** **DASH-1** (after LIST-1 for shared filters).

---

## Program H — Visual task boards (**VTB**)

| Slice | What | Done when |
| --- | --- | --- |
| VTB-1 | Board on any task-extending table; columns = choice field (e.g. State) | Drag card updates State |
| VTB-2 | Swimlanes (Assignment group / Priority) | Board groups by lane |
| VTB-3 | Personal + shared boards; filter membership | Team shares “Incident triage” board |

**First proceed:** **VTB-1**.

---

## Program I — Virtual Agent (**VA**)

| Slice | What | Done when |
| --- | --- | --- |
| VA-1 | Conversation topics + intents (keyword / menu) | Employee opens Agent, picks “Reset password” |
| VA-2 | Topic steps: message, choice, collect variable, create catalog request / record | Topic opens a request with filled variables |
| VA-3 | Handoff to live queue (creates task + notifies group) | “Talk to agent” creates case |
| VA-4 | Embed on Employee Center | Portal shows Agent launcher |

**First proceed:** **VA-1** (after CAT-1…CAT-3 preferred).

---

## Program J — Schema UX (**SCHEMA**)

| Slice | What | Done when |
| --- | --- | --- |
| SCHEMA-1 | Table extension UX in Studio (parent task → child inherits fields) | Admin creates `u_facility_request` extending task |
| SCHEMA-2 | Dictionary overrides (label, mandatory, default) on child | Child field label differs without new column |
| SCHEMA-3 | Class / hierarchy browser for extensible tables | Tree view of table lineage |

**First proceed:** **SCHEMA-1**.

---

## Program K — Import depth (**IMP**)

| Slice | What | Done when |
| --- | --- | --- |
| IMP-1 | Coalesce fields UI (update vs insert) | Re-import updates same CI by asset tag |
| IMP-2 | Saved transform maps reusable | Same map used for weekly CSV |
| IMP-3 | Field transform actions (ignore, constant, scripted map — safe sandbox) | Map source “Active” Y/N → boolean |
| IMP-4 | Import history + error rows download | Failed rows exportable |

**First proceed:** **IMP-1**.

---

## Program L — CMDB + service data model (**CMDB**)

| Slice | What | Done when |
| --- | --- | --- |
| CMDB-1 | CI class hierarchy (base CI → Hardware → Server / Network …) as dictionary extensions | Classes install from CMDB package upgrade |
| CMDB-2 | Suggested relationship types + CI Relationship UI | Admin links Server → Application |
| CMDB-3 | Dependency map (read-only graph for one CI) | Open CI → see upstream/downstream |
| CMDB-4 | CSDM-aligned foundation tables (Business Service, Application Service, Offerings — Nexora names) | Services link to CIs; incident can reference service |
| CMDB-5 | CI Class Manager Studio page | Non-SQL admin manages classes/fields/rels |
| CMDB-6 | Tie ITSM: incident/problem/change optional CI + impact from relationships | Change on Server lists related apps |

**First proceed:** **CMDB-1** (after SCHEMA-1).

---

## Program M — Security posture (**SEC**)

| Slice | What | Done when |
| --- | --- | --- |
| SEC-1 | Security posture dashboard: MFA enrollment %, API keys, password policy, ACL deny coverage | Admin sees red/yellow/green checklist |
| SEC-2 | Hardening toggles: session timeout, IP allowlist (optional), attachment type limits | Changes audit-logged |
| SEC-3 | Shared-responsibility doc page in-product (platform vs customer duties) | Operator + customer admin see clear split |
| SEC-4 | Access analyzer: “why can X read Y?” explains matching ACL | Debug access without guessing |

**First proceed:** **SEC-1**.

---

## Program N — Scripting platform (**SCRIPT**)

| Slice | What | Done when |
| --- | --- | --- |
| SCRIPT-1 | Script Include–style **shared functions** (sandboxed JS or expression lib) callable from BR / flow / transform | One `getManager(person)` reused |
| SCRIPT-2 | Server script editor with lint + deny dangerous APIs | Cannot open sockets / raw JDBC from scripts |
| SCRIPT-3 | Client script catalog polish (onLoad / onChange / onSubmit) across forms + catalog vars | Matches CS-1 model on catalog |
| SCRIPT-4 | Script execution log + kill switch per instance | Admin disables custom scripts in prod |

**First proceed:** **SCRIPT-1** (after FLOW-1 helpful).

---

## Program O — ITSM operational depth (**ITSM**)

| Slice | What | Done when |
| --- | --- | --- |
| ITSM-1 | Incident desk UX: assignment, major incident flag, caller, CI, related knowledge | Full agent path on Work |
| ITSM-2 | Problem: link incidents, root cause, known error → knowledge | Problem closes with KE article |
| ITSM-3 | Change: types (standard/normal/emergency), approval flow, CAB calendar list | Normal change requires approval |
| ITSM-4 | Service catalog IT items wired to record producers + fulfilment flows | “Something broken” creates incident via CAT-3 |
| ITSM-5 | SLA definitions OOTB for P1–P3 + breach notices | Clock visible on incident |

**First proceed:** **ITSM-1** (best after CAT-3, FLOW-3, CMDB-2).

---

## Later programs (name when ready)

| Program | Scope |
| --- | --- |
| **ITAM** | Asset lifecycle, stockrooms, licenses linked to CI |
| **ITOM** | Event → alert → CI, basic health |
| **SECOPS** | Security case workflow depth |
| **SPM** | Demand → project |
| **INTEG** | Outbound REST spoke, inbound webhooks (beyond import) |
| **EMAIL** | Inbound email → create/update record |
| **MOBILE** | Responsive Work + portal PWA |

---

## Definition of “completely works”

A feature counts as **parity-complete** when all of these are true:

1. **Admin can configure it** in Studio or Admin without a code deploy.
2. **Agent / employee can complete the happy path** on Work or Employee Center.
3. **ACL + update sets** apply (config moves dev → UAT → prod).
4. **Package upgrade** seeds or migrates defaults safely.
5. **Proof script** (or documented API sequence) passes on the live stack.

“Looks like ServiceNow” is **not** a goal. “Does the same administrator and agent jobs end-to-end” is.

---

## How we ship each slice

1. User names one slice id (e.g. `CAT-1`).
2. Implement backend + UI + package version if needed.
3. Add/adjust proof script under repo scripts.
4. Update this plan’s status table for that slice → Done.
5. Update [kernel-plan.md](kernel-plan.md) “Next” pointer.
6. Stop. No commit unless asked.

---

## Status tracker

| Program | Slices | Status |
| --- | --- | --- |
| NAV | NAV-1…NAV-4 | Done |
| LIST | LIST-1…LIST-5 | LIST-1…LIST-5 Done |
| FORM | FORM-1…FORM-4 | FORM-1…FORM-4 Done |
| CAT | CAT-1…CAT-6 | CAT-1…CAT-6 Done |
| KM | KM-1…KM-5 | KM-1…KM-5 Done |
| FLOW | FLOW-1…FLOW-5 | FLOW-1…FLOW-5 Done |
| DASH | DASH-1…DASH-4 | DASH-1…DASH-4 Done |
| VTB | VTB-1…VTB-3 | VTB-1…VTB-3 Done |
| VA | VA-1…VA-4 | VA-1…VA-4 Done |
| SCHEMA | SCHEMA-1…SCHEMA-3 | SCHEMA-1…SCHEMA-3 Done |
| IMP | IMP-1…IMP-4 | IMP-1…IMP-4 Done |
| CMDB | CMDB-1…CMDB-6 | CMDB-1…CMDB-6 Done |
| SEC | SEC-1…SEC-4 | SEC-1…SEC-4 Done |
| SCRIPT | SCRIPT-1…SCRIPT-4 | SCRIPT-1…SCRIPT-4 Done |
| ITSM | ITSM-1…ITSM-5 | ITSM-1…ITSM-5 Done |

**Active next (recommended):** **VA-1** (Virtual Agent: chat launcher + topic router).

---

## Effort sketch (order-of-magnitude)

| Phase | Programs | Rough effort |
| --- | --- | --- |
| A | NAV, LIST, FORM | Medium |
| B | CAT, KM, FLOW | Large |
| C | DASH, VTB, VA | Large |
| D | SCHEMA, IMP, CMDB | Large |
| E | SEC, SCRIPT | Medium |
| F | ITSM (+ later apps) | Large |

Full parity is a **multi-month program of named slices**, not one epic. The slice list above is the complete backlog for ServiceNow-like CSA-domain capability in Nexora.
