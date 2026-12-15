# Platform UI design system (TechEarnest CRM)

This product uses the same look-and-feel tokens and patterns as TechEarnest CRM. Source of truth for colors and spacing: `frontend/src/index.css` (`:root`).

## Customize the whole app

Edit the `--te-*` variables at the top of `frontend/src/index.css`. Legacy aliases (`--accent`, `--canvas`, `--line`, …) follow those tokens automatically.

| Token | Default | Use |
| --- | --- | --- |
| `--te-font` | IBM Plex Sans | UI typeface |
| `--te-primary` | `#1d4ed8` | Primary actions / links |
| `--te-primary-dark` | `#1e3a8a` | Hover |
| `--te-primary-light` | `#eff6ff` | Soft selection fills |
| `--te-page-bg` | `#f1f5f9` | App canvas |
| `--te-surface` | `#ffffff` | Panels, top bar |
| `--te-text` | `#0f172a` | Body text |
| `--te-text-secondary` | `#475569` | Labels / meta |
| `--te-border` | `#e2e8f0` | Dividers |
| `--te-radius` | `6px` | Controls / panels |

## Canonical screens (from `CRM - Techearnest`)

| Pattern | Platform component | Customize |
| --- | --- | --- |
| **List view** | `ModuleListShell` + `ListView` | Search, filter panel, saved filters, sort, pagination, CSV, bulk delete, **Customize list** |
| **Create form** | `RecordFormShell` (mode `create`) | Cancel / Save / Save and New; **Edit page layout** |
| **Update form** | `RecordFormShell` (mode `update`) | Cancel / Save / Update / Delete; related tabs + activity |
| **Form sections** | `RecordFormSection` | Driven by form layout sections (2-column field grid) |
| **Layout config** | `TableLayoutEditor` (Studio + modal) | Form sections, list columns, sort, related lists |
| **Shell** | `AppShell` | Work / Admin / Studio navigator |

Source CRM paths: `ModuleListShell`, `ZohoCreateShell`, `RecordShell`, `FormLayoutEditorModal`.

## Rules

1. Prefer CSS variables over hard-coded hex in new UI.
2. Primary actions use `.btn-accent` (or `.btn-primary`).
3. Forms use `.form-control` / `.form-select` (CRM control sizing already applied).
4. Lists use `.module-list-shell` / `.list-banner` chrome.

## CRM parity map

| CRM | Platform |
| --- | --- |
| `ModuleListShell` | `ListView` + `.module-list-shell` |
| `RecordShell` create/edit | TablePage form header + sectioned form |
| Manage columns / list views | `TableLayoutEditor` list columns + sort |
| Design tokens `_tokens.scss` | `:root` `--te-*` in `index.css` |
