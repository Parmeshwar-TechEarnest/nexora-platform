# Data, metadata, and security model

## 1. Storage strategy (hybrid - recommended)

| Layer | Content | Physical form |
|-------|---------|---------------|
| Platform catalog | Table/column/ACL/flow/form definitions | Relational metadata tables |
| First-party apps | Incident, user, org, … | Relational tables + migrations |
| Customer extensions | Custom fields/tables | Extension JSONB and/or EAV; indexed fields in search |
| Audit | Field history | Append-only audit tables or event log |
| Attachments | Files | Object store keys in DB row |

**Expert validation:** Is hybrid acceptable vs full EAV like ServiceNow?

## 2. Standard columns (every business table)

| Column | Purpose |
|--------|---------|
| `id` | UUID primary key (sys_id equivalent) |
| `organization_id` | Tenant isolation |
| `created_at`, `created_by` | Audit |
| `updated_at`, `updated_by` | Audit |
| `sys_class_name` / `table_id` | Optional CMDB-style class (later) |
| `active` | Soft delete / retire |

## 3. Metadata catalog (minimum entities)

- `meta_table`, `meta_column`, `meta_choice`  
- `meta_reference` (column -> target table)  
- `meta_index` (performance)  
- `meta_form`, `meta_form_section`, `meta_list`  
- `security_acl` (resource, op, roles, condition script/query)  
- `security_role`, `security_group`, memberships  
- `app_package`, `app_version`, `app_installation`  
- `flow_definition`, `flow_instance`, `flow_task`  
- `business_rule`  

## 4. ACL model (normative)

**Resource types:** `table`, `field`, `ui_action`, `flow`, `report`, `api_endpoint`

**Operations:** `create`, `read`, `write`, `delete`, `execute`

**Grantee:** role, group, or conditional script (phase 2)

**Row condition:** encoded query evaluated against current row (read/write/delete)

**Evaluation:**

1. Deny rules first (if any match -> deny)  
2. Require allow for operation (default deny)  
3. Row ACLs merged into SQL WHERE for list/read  

## 5. Scoped applications

Each app has:

- `scope_prefix` (e.g. `x_acme_itsm`)  
- Owned tables default: only that scope's ACLs apply  
- **Cross-scope privilege:** explicit ACL on target table (e.g. read `core.user`)

**Upgrade:** App package version N->N+1 runs migration scripts; customer overrides in separate layer (customizations) - ask experts how SN handles "customer override vs vendor upgrade".

## 6. Import set pattern

```text
import_set_run
  -> staging_table (raw columns)
  -> transform_map (field map + optional script)
  -> target_table (upsert key)
  -> import_log (errors per row)
```

## 7. CMDB-ready relationships (when needed)

```text
cmdb_ci (base row + class)
cmdb_rel_type (metadata: allowed parent/child classes)
cmdb_rel_ci (parent_id, child_id, rel_type_id)
```

Impact analysis: recursive query or materialized paths (phase 2).

## 8. Data retention & GDPR

- Tenant export (JSON/CSV bundle)  
- Tenant delete workflow (cooling period)  
- Legal hold flag on records (phase 2)  

## 9. Meeting checklist - security

- [ ] Confirm default-deny ACL model matches SN expectations  
- [ ] Field-level security on API and export  
- [ ] Break-glass admin auditing  
- [ ] Secrets never in business tables  
