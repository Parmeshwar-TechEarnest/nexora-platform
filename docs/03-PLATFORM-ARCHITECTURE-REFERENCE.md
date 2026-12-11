# Platform architecture reference

## 1. Logical architecture

```text
+---------------------------------------------------------------------+
| Clients: Web UI | Mobile (later) | REST/GraphQL | Integrations     |
+----------------------------------+----------------------------------+
                                   |
+----------------------------------v----------------------------------+
| Edge: TLS, WAF, rate limit, tenant resolution (subdomain/header)    |
+----------------------------------+----------------------------------+
                                   |
+----------------------------------v----------------------------------+
| API gateway / BFF                                                   |
|   - AuthN session / JWT                                             |
|   - AuthZ -> ACL service (every route)                              |
|   - Entitlements check (plan limits)                                |
+---------------+------------------+----------------------------------+
                |                  |
    +-----------v-----------+  +---v------------------------+
    | Metadata service      |  | Runtime service            |
    | (catalog cache)       |  | CRUD + rules + UI          |
    +-----------+-----------+  +---+------------------------+
                |                  |
    +-----------v------------------v----------------------------------+
    | Domain services (optional split by bounded context)             |
    |   IAM | Studio | Workflow | Notification | Search               |
    +-----------+------------------+----------------------------------+
                |                  |
    +-----------v-----------+  +---v------------------+
    | PostgreSQL            |  | Redis / cache        |
    | (tenant-scoped)       |  | metadata + sessions  |
    +-----------+-----------+  +----------------------+
                |
    +-----------v-----------+  +------------------+  +---------------+
    | Object storage        |  | Search (OpenSearch)|  | Message queue |
    | attachments           |  | per region         |  | workers       |
    +-----------------------+  +------------------+  +---------------+
```

## 2. Request path (read record)

1. Resolve **tenant** + **user** + **roles/groups**
2. Load **table metadata** (cache)
3. **ACL**: table read + row conditions -> SQL predicates
4. Execute query with `organization_id` + ACL predicates
5. **Field ACL**: mask columns in response
6. Audit if sensitive table

## 3. Request path (write record)

1. Entitlements (quota, module enabled)
2. ACL create/write + field ACL
3. **Business rules (before)** - sync validation
4. Transactional persist + audit diff
5. Emit **domain event** (after commit)
6. Workers: workflows, notifications, search index, webhooks

## 4. Workflow worker

- Consumes events idempotently (`event_id`, `step_id`)
- Loads flow definition version bound at start or "latest" policy (document choice)
- Creates tasks, waits for timers (scheduled jobs), updates record via API (not bypass ACL)

## 5. Metadata cache invalidation

- On studio publish: bump `catalog_version` for tenant (or global for system apps)
- Runtime pods subscribe / poll invalidation

## 6. Deployment topology (year 1)

| Environment | Purpose |
|-------------|---------|
| Global control plane | Signup, billing webhooks, tenant->region registry (minimal PII) |
| Regional stack (x N) | App + DB + search + queue + storage |
| Dev / Test / Prod | Per region or shared non-prod with synthetic tenants |

## 7. Observability

- Structured logs with `tenant_id`, `user_id`, `trace_id`
- Metrics: API latency, queue lag, flow failures, ACL denials
- **No** cross-tenant log aggregation without redaction policy

## 8. Questions for ServiceNow architects

- How do they separate **transaction** vs **reporting** vs **search** consistency?
- Recommended pattern for **package install** without full instance clone?
- Typical failure modes when **scoped app** crosses into global tables?
