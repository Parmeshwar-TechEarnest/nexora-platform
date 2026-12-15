# Payroll engine (HR Phase 6 — program 4)

Rules-based pay runs and payslips. Public concepts only — not a full statutory suite.

**Principle:** configuration tables for pay periods and earnings/deductions; generate payslip records; CSV export. Country packs later.

**Order in Phase 6:** … → E-sign → **Payroll engine**.

**Out of scope until named:** tax engines, bank ACH, multi-currency GL posting.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| PAY-1 | Pay period + definitions | Pay period, earning, deduction tables; seed defaults | Admin can open periods and codes |
| PAY-2 | Generate payslips | Run for a period creates payslip rows from profiles | Payslips list for employees |
| PAY-3 | CSV export | Download period results | File opens in a spreadsheet |

**First proceed:** **PAY-1**.

---

## Status

| Slice | Status |
| --- | --- |
| PAY-1 Pay period + definitions | Done (PAYR v1 + `/apps/payroll` + seed codes) |
| PAY-2 Generate payslips | Done (PAYR v2 Payslip + `POST /api/payroll/periods/{id}/generate`) |
| PAY-3 CSV export | Done (`GET /api/payroll/periods/{id}/export.csv` + Export CSV on `/apps/payroll`) |

---

## PAY-1 package

| Item | Detail |
| --- | --- |
| Code | `PAYR` — enable in Instance Manager, install from Admin |
| Tables | Pay period, Earning code, Deduction code |
| Seed | Current-month Open period; REG / OT / BONUS; TAX / HEALTH |
| UI | `/apps/payroll` |
| Proof | `backend/check-pay1-payroll.ps1` → `PAY1_PAYROLL_OK` |

---

## PAY-2 generate

| Item | Detail |
| --- | --- |
| Table | Payslip (extends task — Opened for, number `PSL`) |
| API | `POST /api/payroll/periods/{periodId}/generate` (ADMIN / HR_AGENT) |
| Logic | One payslip per employee profile for the period; gross/deduction from enabled code defaults (demo fallback 5000 / 10%); idempotent skip if already present |
| UI | Generate on `/apps/payroll`; employee list on Payroll + My HR |
| Proof | `backend/check-pay2-payroll.ps1` → `PAY2_PAYROLL_OK` |

---

## PAY-3 CSV export

| Item | Detail |
| --- | --- |
| API | `GET /api/payroll/periods/{periodId}/export.csv` (ADMIN / HR_AGENT) |
| Columns | number, person_id, person_name, username, job, department, gross/deduction/net, status, short_description |
| UI | **Export CSV** on each period on `/apps/payroll` |
| Proof | `backend/check-pay3-payroll.ps1` → `PAY3_PAYROLL_OK` |

---

## How we ship

1. Publish package version for PAYR.  
2. Seed defaults on install.  
3. Live proof script.  
4. No commit unless asked.
