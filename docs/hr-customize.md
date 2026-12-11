# Customize HR Service Delivery

Prefer the **HRSD package** (tables, catalog, flows, templates, knowledge) over new Java. Use Studio / update sets to change configuration on an instance; promote with the same artifacts.

## Add a catalog item

1. Open **HR services** (Service Catalog) or export an update set from a builder instance.
2. Add an item with a topic (Benefits, Payroll, Life events, Workplace), questions, and fulfillment.
3. Default fulfillment creates a **Fulfillment** / HR work row. To start a lifecycle journey, set fulfillment **target table** to `Lifecycle event` and use a short description that matches a business rule (for example `Start leave journey`).
4. Reinstall or upgrade is not required for catalog rows added via Studio; package upgrades only add missing OOTB items by name.

**Worked example:** duplicate *Benefits question*, rename to *Retirement plan question*, change the assignment group to `HR Payroll`, keep topic Benefits. Employees see it under Employee Center → Benefits.

## Change an assignment group

- Catalog fulfillment and flow **TASK** steps store the group name (`HR General`, `HR Payroll`, `IT Onboarding`, `Facilities`, …).
- Edit the catalog item fulfillment or the flow step assignment group. Ensure the group exists under Users & Groups and has create/read access on the task table if fulfillment is group-based.

## Edit a lifecycle journey flow

- Flows are named **Hire**, **Transfer**, **Leave**, **Offboarding** on table **Lifecycle event**, condition **Event**.
- Steps: `APPROVAL` (person field), `TASK` (HR case + group), `SET` (profile / employment history), `NOTIFY`.
- Leave OOTB asks **Manager** first; other journeys open checklist tasks immediately.
- After you change a flow in Studio, test by creating a Lifecycle event with that Event value.

## Add a letter template

1. Open **Document template** (HR Service Delivery).
2. Add Name, Subject, Body. Tokens use field labels in braces, for example `{Opened for}`, `{Job}`, `{Department}`, `{Start date}`, `{Location}`, `{Manager}`, `{Number}`.
3. Generate from an HR case (agent UI or related list). New letters start as **Draft**, ask **Approver** (profile manager when set), then mark **Issued**.
4. Print / PDF: open the letter’s print-ready HTML (`Print` on My HR / HRSD).

## Knowledge articles

- Table **HR knowledge**. Set **Published** = Yes for Employee Center. Topic should match catalog topics.

## Prefer package path

New HR features should use dictionary tables + record API + Employee Center / `/apps/hrsd`. See [hr-legacy-api.md](hr-legacy-api.md) for the old `/api/hr` compat surface.
