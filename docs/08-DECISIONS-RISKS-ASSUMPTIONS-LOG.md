# Decisions, risks, and assumptions log

**Meeting date:** _______________  
**Facilitator:** _______________  
**Attendees:** _______________

---

## Decisions (ADR-lite)

| ID | Decision | Rationale | Date | Owner |
|----|----------|-----------|------|-------|
| D-001 | | | | |
| D-002 | | | | |
| D-003 | | | | |

---

## Assumptions (validate with experts)

| ID | Assumption | Validated? | Notes |
|----|------------|------------|-------|
| A-001 | Hybrid DB (relational + JSONB extensions) is sufficient for PaaS | ☐ | |
| A-002 | Incident app can launch without full CMDB | ☐ | |
| A-003 | Multi-tenant single region OK for first 12 months | ☐ | |
| A-004 | Flow MVP without visual designer is acceptable internally | ☐ | |
| A-005 | Teachearnest CRM remains separate product; patterns may be reused | ☐ | |

---

## Risks

| ID | Risk | Impact | Likelihood | Mitigation |
|----|------|--------|------------|------------|
| R-001 | ACL engine wrong -> security incident | High | Med | External review; pen test |
| R-002 | Upgrade merges break customer studio | High | Med | Package versioning; diff tool |
| R-003 | Scope creep vs ServiceNow parity | Med | High | Parity matrix W column |
| R-004 | CRM and platform compete for same team | Med | Med | Separate backlog/repo |
| R-005 | Regional compliance blocks first enterprise deal | High | Low | Early legal review |

---

## Open questions (post-meeting)

| ID | Question | Assigned | Due |
|----|----------|----------|-----|
| Q-001 | | | |
| Q-002 | | | |

---

## Action items

| ID | Action | Owner | Due |
|----|--------|-------|-----|
| ACT-001 | Update parity matrix v1.1 with expert marks | | |
| ACT-002 | Draft ADR tenancy + region | | |
| ACT-003 | 90-day platform kernel backlog | | |

---

## Expert quotes / warnings (verbatim)

> 

> 
