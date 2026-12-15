# ServiceNow parity - capability matrix (workshop worksheet)

**Instructions:** For each row set **Priority**: `M` Must (platform MVP) | `S` Should (phase 2) | `W` Won't | `U` Unknown  
**Expert notes:** capture in last column during meeting.

Legend - **SN** = common ServiceNow capability area.

---

## A. Platform kernel & tenancy

| ID | Capability | SN reference | Our plan (summary) | P | Expert notes |
|----|------------|--------------|-------------------|---|--------------|
| A1 | Multi-tenant org isolation | Instance / domain | `organization_id` + middleware; optional RLS | | |
| A2 | Dedicated instance / DB tier | Dedicated instance | Enterprise SKU; automated provision | | |
| A3 | Regional data residency | Data centers | Regional shards; tenant->region pin | | |
| A4 | SSO (SAML/OIDC) | SSO | IdP per org; JIT provisioning | | |
| A5 | MFA | MFA policies | TOTP/WebAuthn phase 2 | | |
| A6 | Delegated admin / impersonation | Delegation | Audit-heavy; break-glass only | | |
| A7 | Service accounts / API keys | Integration credentials | Scoped keys + rotation | | |
| A8 | Audit log (who/when/what) | Audit | Field + record history | | |
| A9 | Journal / activity stream | Activity formatter | Per-record timeline | | |
| A10 | File attachments | Attachments | Object storage; virus scan | | |
| A11 | Email inbound/outbound | Email actions | Inbound rules; templates | | |
| A12 | Scheduled jobs | Scheduled jobs | Cron + job queue | | |
| A13 | Event registry / bus | EMS | Domain events -> subscribers | | |
| A14 | Upgrade / release tracks | Patches / upgrades | Versioned platform + app packages | | |

---

## B. Metadata & studio

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| B1 | Table creator (sys_db_object) | Tables & Columns | Metadata tables + physical hybrid storage | | |
| B2 | Column types & dictionary | Dictionary | Text, int, choice, ref, date, journal… | | |
| B3 | Choice lists (sys_choice) | Choices | Central + scoped choices | | |
| B4 | Reference fields | Reference | FK + metadata integrity | | |
| B5 | Form layout designer | Form designer | Sections, related lists | | |
| B6 | List layout / views | List layout | Columns, sort, filter | | |
| B7 | UI policies | UI policy | Show/hide/mandatory on conditions | | |
| B8 | Client scripts | Client script | Sandbox g_form (CS-1) | Done | |
| B9 | Related lists | Related lists | Metadata-driven | | |
| B10 | Encoded query / conditions | Conditions | Filter + ACL conditions | | |
| B11 | Scoped applications | Scoped apps | Namespace + cross-scope ACL | | |
| B12 | App export/import | Update sets / Store | JSON package + pipeline | | |
| B13 | Clone instance (dev) | Clone | Snapshot tenant metadata + optional data | | |
| B14 | Custom tables on upgrade | Merge upgrades | Migration scripts per app version | | |

---

## C. Security (ACLs)

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| C1 | Table ACL (CRUD) | ACL | Role/group based | | |
| C2 | Field ACL (read/write) | Field ACL | Column strip/mask | | |
| C3 | Row-level ACL (conditions) | ACL conditions | Query predicate injection | | |
| C4 | ACL evaluation order / deny wins | ACL order | Document algorithm | | |
| C5 | Roles & groups | Groups / roles | Many-to-many | | |
| C6 | Elevated roles / security admin | admin | Separate elevation audit | | |
| C7 | Data scope (global vs app) | Application scope | Scoped ACL default deny cross-scope | | |
| C8 | Export / report ACL | Reporting ACL | Same engine | | |
| C9 | REST API ACL | ACL | Token + same rules | | |
| C10 | Encryption at rest / in transit | Platform encryption | TLS; KMS per region | | |

---

## D. Automation & process

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| D1 | Business rules (sync) | Business rule | Before/after CRUD | | |
| D2 | Async business rules | Async BR | Queue | | |
| D3 | Workflow / Flow | Flow Designer | State machine MVP -> visual later | | |
| D4 | Approvals (any/all/%) | Approval | Task table + notifications | | |
| D5 | SLAs & timers | SLA | Schedule + pause/on hold | | |
| D6 | On-call / escalation | Escalation | Phase 2 | | |
| D7 | Notifications (email/in-app) | Notifications | Templates + subscriptions | | |
| D8 | UI actions / buttons | UI action | Metadata actions | | |
| D9 | Subflows | Subflow | Reusable flow fragments | | |
| D10 | Script includes / reuse | Script include | Sandboxed library phase 2 | | |

---

## E. Integration

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| E1 | REST API (Table API style) | REST | CRUD + query | | |
| E2 | Webhooks outbound | Outbound REST | Event-driven | | |
| E3 | Import sets | Import sets | Stage -> transform -> target | | |
| E4 | Transform maps | Transform map | Field mapping + scripts | | |
| E5 | MID server / agent | MID | Agent for private network phase 3 | | |
| E6 | Spoke / integration hub | IntegrationHub | Connector framework phase 2 | | |
| E7 | Rate limits / throttling | API limits | Per tenant entitlements | | |

---

## F. ITSM & service management (applications)

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| F1 | Incident management | ITSM Incident | App on platform P3 | | |
| F2 | Problem management | Problem | Phase after Change | | |
| F3 | Change management | Change | CAB approval flows | | |
| F4 | Service catalog | Catalog | Item variables + fulfillment | | |
| F5 | Request fulfillment | RITM | Linked to catalog | | |
| F6 | Knowledge management | Knowledge | KB + linking to incident | | |
| F7 | Major incident | Major incident | Phase 2 | | |
| F8 | Walk-up / agent workspace | Workspace | Dedicated UI phase 2 | | |

---

## G. CMDB & asset

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| G1 | CI classes & hierarchy | CMDB classes | Metadata class extends | | |
| G2 | Relationship types | CI relationships | Rel table + types | | |
| G3 | Service mapping | Service portfolio | Phase 3 | | |
| G4 | Discovery | Discovery | Won't initial / partner | | |
| G5 | Asset / ITAM lite | Asset | Simple asset table early | | |

---

## H. Analytics & portal

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| H1 | Dashboards | Performance Analytics | Widgets + reports MVP | | |
| H2 | Report designer | Reports | Saved queries + export | | |
| H3 | Service portal | Service Portal | Portal phase 2 | | |
| H4 | Virtual agent | Virtual Agent | Optional AI later | | |

---

## I. SaaS commercial

| ID | Capability | SN reference | Our plan | P | Expert notes |
|----|------------|--------------|----------|---|--------------|
| I1 | Plans & entitlements | Licensing | Feature flags + limits in API | | |
| I2 | Seat-based billing | User subscription | Stripe/similar | | |
| I3 | Module SKUs | App licenses | Per-app entitlement | | |
| I4 | Usage metering | - | API/storage/flow runs | | |
| I5 | Trial provisioning | - | Time-boxed entitlements | | |

---

## Workshop rollup (fill after meeting)

| Priority | Count | Top gaps |
|----------|-------|----------|
| M | | |
| S | | |
| W | | |
| U | | |

**Top 5 expert warnings:**

1.  
2.  
3.  
4.  
5.  
