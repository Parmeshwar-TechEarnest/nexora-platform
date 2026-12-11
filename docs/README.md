# Platform strategy meeting pack (ServiceNow experts)

**Purpose:** Prepare for workshops with ServiceNow practitioners. This folder is **strategic planning only** and is **not** part of the Teachearnest CRM application codebase or release process.

**Do not** treat these documents as implementation specs for the current CRM repo unless explicitly adopted in a separate program.

## How to use

1. Read **09-ONE-PAGER-EXECUTIVE-SUMMARY.md** before the meeting (5 min).
2. Run the meeting from **00-MEETING-AGENDA-AND-OBJECTIVES.md**.
3. Use **02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md** as the live checklist - mark gaps and priorities.
4. Capture outcomes in **08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md**.
5. Send experts **07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md** 24-48 hours ahead (optional).

## Document index

| File | Audience | Use in meeting |
|------|----------|----------------|
| [00-MEETING-AGENDA-AND-OBJECTIVES.md](./00-MEETING-AGENDA-AND-OBJECTIVES.md) | Facilitator | Agenda, timings, success criteria |
| [01-PLATFORM-VISION-AND-POSITIONING.md](./01-PLATFORM-VISION-AND-POSITIONING.md) | All | What we build vs ServiceNow |
| [02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md](./02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md) | Technical + SN experts | Gap / parity workshop |
| [03-PLATFORM-ARCHITECTURE-REFERENCE.md](./03-PLATFORM-ARCHITECTURE-REFERENCE.md) | Architects | Layers, services, events |
| [04-DATA-METADATA-AND-SECURITY-MODEL.md](./04-DATA-METADATA-AND-SECURITY-MODEL.md) | Architects + security | Tables, ACLs, studio |
| [05-MULTI-TENANCY-BILLING-RESIDENCY.md](./05-MULTI-TENANCY-BILLING-RESIDENCY.md) | Product + legal/ops | SaaS models, DPA, regions |
| [06-MODULE-ROLLOUT-ROADMAP.md](./06-MODULE-ROLLOUT-ROADMAP.md) | Product + delivery | Phased apps on platform |
| [07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md](./07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md) | SN experts | Validation questions |
| [08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md](./08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md) | PM | Live notes template |
| [09-ONE-PAGER-EXECUTIVE-SUMMARY.md](./09-ONE-PAGER-EXECUTIVE-SUMMARY.md) | Leadership | Single-page brief |

## Download / share

- **From Git:** Zip this folder: `docs/platform-strategy/` (exclude if your policy keeps strategy docs private).
- **From Cursor/VS Code:** Right-click folder -> Download, or copy files to SharePoint/Teams.
- **PDF:** Open each `.md` in VS Code / Typora / Pandoc, or paste into Word/Google Docs -> Export PDF.

## Relationship to Teachearnest CRM

| Teachearnest CRM (current repo) | This platform program |
|--------------------------------|------------------------|
| Product CRM + partial platform (Studio, ACLs, workflows) | Target **full** metadata-driven PaaS + ITSM-style modules |
| Single-product delivery | Separate roadmap and optionally separate repo later |
| No change required for this meeting pack | Documents only |
