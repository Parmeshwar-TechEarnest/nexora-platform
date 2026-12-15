# Client scripts (parity B8)

Form-side scripts that run in the browser with a small **g_form** API. Not full ServiceNow client script parity.

**Principle:** store scripts per dictionary table; run only through a sandbox that exposes `getValue` / `setValue` / messages / submit cancel. Block obvious host access on save. Prefer UI policies when hide/require/read-only is enough.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| CS-1 | onLoad / onChange / onSubmit | Table scripts + Studio create + form runner | Script can set a field on change and block submit |
| CS-2 | Studio editor polish | Syntax help, test run, disable without delete | Admin can manage scripts safely |
| CS-3 | Update set capture | Client scripts in update sets | Promote scripts like UI policies |

**First proceed:** **CS-1**.

---

## Status

| Slice | Status |
| --- | --- |
| CS-1 onLoad / onChange / onSubmit | Done |
| CS-2 … CS-3 | Planned |

---

## g_form API (CS-1)

| Method | Behavior |
| --- | --- |
| `getValue(field)` | Current form value (field **name**) |
| `setValue(field, value)` | Update form value |
| `addErrorMessage(text)` | Show error on the form |
| `clearMessages()` | Clear script errors |
| `isNewRecord()` | True when creating |

`onChange` receives `control` = field name. `onSubmit` may `return false` to cancel save.
