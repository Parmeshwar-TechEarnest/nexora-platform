# Kernel plan

This is the plan we follow now. [first-live-release.md](first-live-release.md) and the later slices in [platform-base.md](platform-base.md) stay paused. Harbor, HR Service Delivery, and the modules already installed stay as they are.

One slice at a time. Say proceed, that slice is built, then we stop.

## Already on the kernel

A new company gets an instance, a subscription, a first admin, people, groups, and roles. Every row belongs to that instance. The admin installs only a product on the subscription.

Tables, fields, forms, lists, references, and choices come from the dictionary. Access rules cover the table, the field, and the row. A rule can deny. Business rules, flows, approvals, notices, and service levels run on those records. A package installs and upgrades. Configuration moves from development to UAT to production with an update set. Employees use Employee Center on production.

These products are already installed as a first slice: HR Service Delivery, IT Service Management, CMDB, IT Asset Management, IT Operations Management, Customer Service, Security Operations, and one risk in GRC.

## Slices on this plan

| Order | Slice | Status |
| --- | --- | --- |
| 1 | Change the products after the company exists | Done |
| 2 | Show or hide a field from a condition | Done |
| 3 | A job queue and one scheduled job | Done |
| 4 | Search | Done |
| 5 | One report | Done |
| 6 | A plan limit | Done |
| 7 | A database per company | Done. A new company can opt into its own PostgreSQL database for business records. Companies already on the shared database stay there. Dictionary, people, and control-plane rows remain on the shared database. |

## Paused until follow-on work is chosen

- The demand, and any further GRC record
- The five write-ups named in the first live release
- Any new business module
- Reports support saved list conditions and CSV export (H2 depth)
- Admin Workspace and Developer Studio are split: Work for records, Admin for people/install/settings, Studio for dictionary design
- Release tracks (A14): package versions and instances use STABLE or EARLY; upgrades follow the instance track and leave an upgrade history
- API keys (A7): an admin creates a key for a person; callers send `X-Platform-Api-Key` and act as that person; revoke stops the key
- MFA (A5): a person enrolls a TOTP authenticator; password sign-in then requires a 6-digit code; API keys skip this step

## Next

Kernel plan slices 1–7 are done. Program follow-ons A7 and A5 are Done.

**Active program:** Portal builder complete — see [portal-builder-plan.md](portal-builder-plan.md) (**PB-1…PB-5** Done). Journey Designer **JD-1…JD-4** Done. HRIS **HRC-1…HRC-4** Done. Payroll **PAY-1…PAY-3** Done. E-sign **ES-1…ES-3** Done. Client scripts (**CS-1**) Done. HR OOTB (**HR-1…HR-14**) Done.

**Next program:** Platform parity — see [platform-parity-plan.md](platform-parity-plan.md). **NAV-1…NAV-4** Done. **LIST-1…LIST-5** Done. **FORM-1…FORM-4** Done. **CAT-1…CAT-6** Done. **KM-1…KM-5** Done. **FLOW-1…FLOW-4** Done. Next named: **FLOW-5**. One named slice at a time.
