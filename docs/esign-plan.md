# E-sign (HR Phase 6 — program 3)

Send generated HR letters for electronic signature. Public concepts only — not a DocuSign clone.

**Principle:** letters stay on **Generated document**; provider is a thin interface. Stub first; named vendors later. Prefer package fields + API over hard-coded UI only.

**Order in Phase 6:** … → Journey Designer → **E-sign** → Payroll engine.

**Out of scope until named:** full DocuSign/Adobe OAuth, multi-signer routing, embedded iframe signing UI.

---

## Slices

| Order | Slice | What | Done when |
| --- | --- | --- | --- |
| ES-1 | Stub send + Signed | Issue status Sent for signature / Signed; send API; stub callback | Issued letter can be sent and marked Signed |
| ES-2 | Agent / My HR actions | Buttons on HRSD and portal letters | Agent sends; employee sees Signed |
| ES-3 | Named adapter shell | DocuSign or Adobe config + outbound shape | One real provider config without full OAuth polish |

**First proceed:** **ES-1**.

---

## Status

| Slice | Status |
| --- | --- |
| ES-1 Stub send + Signed | Done |
| ES-2 Agent / My HR actions | Done (HRSD send + stub mark signed; portal status) |
| ES-3 Named adapter shell | Done (DocuSign config + outbound envelope shape; no OAuth HTTP yet) |

---

## Letter statuses (ES-1)

`Draft` → `Pending approval` → `Issued` → **`Sent for signature`** → **`Signed`**

---

## How we ship

1. HRSD package version adds e-sign fields / status choices.  
2. `POST /api/esign/letters/{id}/send` and `POST /api/esign/callback`.  
3. Live proof: `check-es1-esign.ps1` / `check-es2-esign.ps1` / `check-es3-esign.ps1`.  
4. No commit unless asked.

---

## ES-3 DocuSign shell

| Item | Detail |
| --- | --- |
| Config | `GET/PUT /api/esign/config` or properties `esign.provider`, `esign.docusign.account.id`, `esign.docusign.base.url`, `esign.docusign.integration.key` |
| Send | When provider is DocuSign, letter gets `provider=DocuSign`, `envelope_id=docusign-…`, and response includes outbound REST shape (`path`, `envelopeDefinition`, `oauth=not_configured`) |
| Not yet | Real OAuth token + HTTP POST to DocuSign |
