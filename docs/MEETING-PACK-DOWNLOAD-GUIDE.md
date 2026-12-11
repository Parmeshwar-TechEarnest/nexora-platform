# How to download and share this meeting pack

This pack lives only under:

`docs/platform-strategy/`

It does **not** modify Teachearnest CRM application code, migrations, or deployments.

---

## Option A - Zip from repository (Windows PowerShell)

From repo root:

```powershell
Compress-Archive -Path "docs\platform-strategy\*" -DestinationPath "$env:USERPROFILE\Downloads\Platform-Strategy-ServiceNow-Meeting-Pack.zip" -Force
```

Share the zip from your **Downloads** folder.

---

## Option B - Zip from repository (Git Bash / macOS / Linux)

```bash
cd docs/platform-strategy
zip -r ~/Downloads/Platform-Strategy-ServiceNow-Meeting-Pack.zip .
```

---

## Option C - Copy folder in Explorer

1. Open `c:\Users\ParmeshwarSuryawansh\CRM\crm\docs\platform-strategy`
2. Copy entire folder to Desktop, OneDrive, or Teams channel
3. Optional: select all `.md` files -> Print to PDF for executives

---

## Option D - Single PDF (ready-made)

**Downloads (PDF):** `Platform-Strategy-ServiceNow-Meeting-Pack.pdf`  
**Downloads (Word, editable):** `Platform-Strategy-ServiceNow-Meeting-Pack.docx`  
**Repo copy:** `docs/platform-strategy/PLATFORM-STRATEGY-MEETING-PACK-FULL.pdf` / `.docx`  
**Source markdown:** `docs/platform-strategy/PLATFORM-STRATEGY-MEETING-PACK-FULL.md`

To regenerate (requires Node):

```powershell
cd docs\platform-strategy
npx --yes md-to-pdf PLATFORM-STRATEGY-MEETING-PACK-FULL.md
npx --yes @mohtasham/md-to-docx PLATFORM-STRATEGY-MEETING-PACK-FULL.md PLATFORM-STRATEGY-MEETING-PACK-FULL.docx
```

After editing the `.docx`, you can export to PDF from Word, or merge changes back into the `.md` files for version control.

---

## Option E - Manual merge order (if rebuilding MD)

For one PDF, merge in this order:

1. `09-ONE-PAGER-EXECUTIVE-SUMMARY.md`
2. `00-MEETING-AGENDA-AND-OBJECTIVES.md`
3. `02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md`
4. `03-PLATFORM-ARCHITECTURE-REFERENCE.md`
5. `04-DATA-METADATA-AND-SECURITY-MODEL.md`
6. `05-MULTI-TENANCY-BILLING-RESIDENCY.md`
7. `06-MODULE-ROLLOUT-ROADMAP.md`
8. `07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md`
9. `08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md`

Tools: [Pandoc](https://pandoc.org/) `pandoc *.md -o Platform-Strategy-Pack.pdf`, or paste into Google Docs.

---

## Suggested email to experts (template)

**Subject:** Pre-read - Platform architecture workshop (ServiceNow alignment)

Hi team,

Ahead of our session on [date], please find attached our draft platform strategy pack. We are **not** aiming to clone ServiceNow UI-we want your help validating the **platform kernel**, **ACL/workflow model**, and **module rollout order**.

Suggested pre-read (15 min): One-pager + workshop questions.  
Main working doc: Parity capability matrix (we will mark M/S/W/N live).

Teachearnest CRM is a separate product track; this discussion is for a future metadata-driven SaaS/PaaS platform.

Thanks,  
[Name]

---

## File list (10 documents + README)

| File |
|------|
| README.md |
| 00-MEETING-AGENDA-AND-OBJECTIVES.md |
| 01-PLATFORM-VISION-AND-POSITIONING.md |
| 02-SERVICENOW-PARITY-CAPABILITY-MATRIX.md |
| 03-PLATFORM-ARCHITECTURE-REFERENCE.md |
| 04-DATA-METADATA-AND-SECURITY-MODEL.md |
| 05-MULTI-TENANCY-BILLING-RESIDENCY.md |
| 06-MODULE-ROLLOUT-ROADMAP.md |
| 07-WORKSHOP-QUESTIONS-FOR-SN-EXPERTS.md |
| 08-DECISIONS-RISKS-ASSUMPTIONS-LOG.md |
| 09-ONE-PAGER-EXECUTIVE-SUMMARY.md |
| MEETING-PACK-DOWNLOAD-GUIDE.md (this file) |
