# Multi-tenancy, billing, and data residency

## 1. Tenancy models (product SKUs)

| SKU | Isolation | Typical buyer | Ops cost |
|-----|-----------|---------------|----------|
| **Shared multi-tenant** | Row-level `organization_id` | SMB, mid-market | Low |
| **Dedicated database** | Same app, separate DB | Enterprise | Medium |
| **Dedicated instance** | Separate deploy + DB | Regulated / large enterprise | High |

**Year 1 recommendation:** Ship **shared MT in one region** + design hooks for dedicated DB; automate dedicated instance in year 2.

## 2. Tenant context (every request)

Required context:

- `organization_id`  
- `data_region_id`  
- `user_id` + roles/groups  
- `app_scope` (when in scoped app)  
- `entitlement_snapshot` (cache)

Middleware rejects requests missing valid tenant binding.

## 3. Regional data plane

```text
Control plane (global, minimal PII)
  tenant registry: id -> region, plan, status
  billing webhooks

Data plane (per region: EU, US, IN, …)
  application clusters
  PostgreSQL (tenant data)
  object storage
  search index
  job workers
```

**Signup:** Customer selects region (or inferred from billing country); **immutable** unless migration project.

## 4. Data residency checklist (contract + architecture)

| Data type | Residency requirement |
|-----------|------------------------|
| Primary business records | Same region as contract |
| Attachments | Same region bucket |
| Backups | Document if replica region used |
| Search index | Co-locate; disclose replicas |
| Application logs | Redact PII; region policy |
| Support access | EU-only staff for EU tenants (process) |
| Subprocessors | DPA appendix (email, payment, CDN) |

## 5. Billing architecture

```text
Stripe (or equivalent)
  ↔ billing_account ↔ organization_id
Entitlements service
  plan -> modules, max_users, max_api, features
Usage meter
  events: api_call, storage_gb, flow_run, import_row
Enforcement
  API gateway + runtime checks (hard limits)
```

### Entitlement examples

| Key | Type | Enforcement point |
|-----|------|-------------------|
| `module.itsm` | boolean | Route + menu + API namespace |
| `seats.max` | int | User create / login |
| `api.rpm` | int | Gateway |
| `storage.max_gb` | int | Attachment upload |
| `sso.enabled` | boolean | IdP config UI |

## 6. Trial & lifecycle

| State | Behavior |
|-------|----------|
| Trial | 14-30 days; limited seats/modules |
| Active | Full entitlements |
| Past due | Grace read-only |
| Suspended | Block login; retain data X days |
| Churned | Export offered; delete after retention |

## 7. ServiceNow expert questions (tenancy & commercial)

1. How do SN partners model **instance fee vs user fee** for MSPs?  
2. Common enterprise objections on **shared instance**-what mitigations sell?  
3. When is **domain separation** inside one instance not enough?  
4. Experience with **cross-region** sandbox clones for dev/test?

## 8. ADR drafts to decide in meeting

| ADR | Options |
|-----|---------|
| ADR-T1 | MT only vs MT + dedicated DB in v1 |
| ADR-T2 | Single region launch vs multi-region day 1 |
| ADR-T3 | Billing: seats only vs seats + usage |
| ADR-T4 | Support access: break-glass with ticket vs standing access |
