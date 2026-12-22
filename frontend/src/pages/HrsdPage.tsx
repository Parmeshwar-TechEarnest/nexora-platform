import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { completeEsignCallback, fetchAssignees, fetchCatalogs, fetchClocks, fetchGroups, fetchRecords, fetchTables, generateDocument, openLetterPrint, saveRecord, sendLetterForSignature } from "../api";
import type { Assignee, CatalogItemSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";
import { HrAgentQueues } from "../components/HrAgentQueues";
import type { QueueKey } from "../components/HrAgentQueues";

const centerLabel: Record<string, string> = {
  General: "General HR",
  Payroll: "Payroll",
  "Employee relations": "Employee relations",
};

const centerGroup: Record<string, string> = {
  General: "HR General",
  Payroll: "HR Payroll",
  "Employee relations": "HR Employee Relations",
};

const stateFilters = ["ALL", "Open", "In progress", "Closed"] as const;
const lifecycleEvents = ["Hire", "Transfer", "Leave", "Offboarding"] as const;

type ProfileCard = {
  id: string;
  number: string;
  department: string;
  job: string;
  location: string;
  startDate: string;
  manager: string;
  status: string;
};

type HistoryRow = {
  id: string;
  job: string;
  department: string;
  startDate: string;
  endDate: string;
};

type ServiceCard = {
  id: string;
  name: string;
  description: string;
  center: string;
  restricted: boolean;
};

type CaseRow = {
  id: string;
  number: string;
  subject: string;
  state: string;
  center: string;
  openedFor: string;
  assignedTo: string;
  assignedToName: string;
};

type LetterRow = {
  id: string;
  number: string;
  subject: string;
  body: string;
  issueStatus: string;
  provider: string;
  envelopeId: string;
};

type TemplateOption = {
  id: string;
  name: string;
};

function serviceCard(item: CatalogItemSummary): ServiceCard {
  const parts = item.detail.split(" — ");
  const center = parts.length > 1 ? parts[0] : "General";
  return {
    id: item.id,
    name: item.name,
    description: parts.length > 1 ? parts.slice(1).join(" — ") : item.detail,
    center,
    restricted: center === "Employee relations",
  };
}

const HRSD_USE_CASES = [
  { name: "Onboarding", summary: "Completes joining formalities and submits documents." },
  { name: "Personal information", summary: "Requests changes to address, phone number or personal details." },
  { name: "Salary & Payroll", summary: "Raises salary, payslip, tax or deduction queries." },
  { name: "Leave & Benefits", summary: "Asks questions about leave policies, insurance and benefits." },
  { name: "HR Documents", summary: "Requests experience letters, salary certificates and employment letters." },
  { name: "Attendance", summary: "Raises attendance correction requests." },
  { name: "Employee Relations", summary: "Reports workplace concerns or conflicts." },
  { name: "Resignation", summary: "Initiates resignation and tracks exit formalities." },
  { name: "Offboarding", summary: "Completes exit checklist and returns company assets." },
  { name: "Policy Queries", summary: "Searches company policies and asks HR questions." },
  { name: "Transfers", summary: "Requests department, location or reporting-manager changes." },
  { name: "Learning & Development", summary: "Requests training or certification support." },
];

export function HrsdPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [services, setServices] = useState<ServiceCard[] | null>(null);
  const [cases, setCases] = useState<CaseRow[]>([]);
  const [people, setPeople] = useState<Assignee[]>([]);
  const [tableId, setTableId] = useState("");
  const [groups, setGroups] = useState<Record<string, string>>({});
  const [selfId, setSelfId] = useState("");
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [selected, setSelected] = useState<ServiceCard | null>(null);
  const [subject, setSubject] = useState("");
  const [description, setDescription] = useState("");
  const [employee, setEmployee] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [query, setQuery] = useState("");
  const [caseFilter, setCaseFilter] = useState<(typeof stateFilters)[number]>("ALL");
  const [profileTableId, setProfileTableId] = useState("");
  const [lifecycleTableId, setLifecycleTableId] = useState("");
  const [profile, setProfile] = useState<ProfileCard | null>(null);
  const [department, setDepartment] = useState("");
  const [job, setJob] = useState("");
  const [location, setLocation] = useState("");
  const [startDate, setStartDate] = useState("");
  const [manager, setManager] = useState("");
  const [status, setStatus] = useState("Active");
  const [lifecycleEvent, setLifecycleEvent] = useState<(typeof lifecycleEvents)[number]>("Hire");
  const [notice, setNotice] = useState<string | null>(null);
  const [documentTableId, setDocumentTableId] = useState("");
  const [letters, setLetters] = useState<LetterRow[]>([]);
  const [templates, setTemplates] = useState<TemplateOption[]>([]);
  const [letterCase, setLetterCase] = useState("");
  const [letterTemplate, setLetterTemplate] = useState("");
  const [historyTableId, setHistoryTableId] = useState("");
  const [history, setHistory] = useState<HistoryRow[]>([]);
  const [nextJob, setNextJob] = useState("");
  const [nextDepartment, setNextDepartment] = useState("");
  const [nextLocation, setNextLocation] = useState("");
  const [nextStart, setNextStart] = useState("");
  const [agentQueue, setAgentQueue] = useState<QueueKey>("my-work");
  const [breachedIds, setBreachedIds] = useState<Set<string>>(() => new Set());
  const [showServices, setShowServices] = useState(false);

  const staff = Boolean(user && (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT")));

  useEffect(() => {
    if (!user) {
      return;
    }
    Promise.all([fetchTables(), fetchCatalogs(), fetchGroups(), fetchAssignees()])
      .then(async ([tables, catalogs, loadedGroups, assignees]) => {
        const hrCase = tables.find((table) => table.label === "HR case" && table.applicationName === "HR Service Delivery");
        if (!hrCase) {
          setMissing(true);
          return;
        }
        const catalog = catalogs.find((item) => item.name === "HR services");
        const names = Object.fromEntries(loadedGroups.map((group) => [group.name, group.id]));
        const mine = assignees.find((person) => person.username === user.username);
        setTableId(hrCase.id);
        setGroups(names);
        setSelfId(mine?.id ?? "");
        setServices((catalog?.items ?? []).map(serviceCard));
        setPeople(assignees);
        setEmployee(assignees[0]?.id ?? "");
        const profileTable = tables.find((table) => table.label === "Employee profile" && table.applicationName === "HR Service Delivery");
        const lifecycleTable = tables.find((table) => table.label === "Lifecycle event" && table.applicationName === "HR Service Delivery");
        const templateTable = tables.find((table) => table.label === "Document template" && table.applicationName === "HR Service Delivery");
        const documentTable = tables.find((table) => table.label === "Generated document" && table.applicationName === "HR Service Delivery");
        const historyTable = tables.find((table) => table.label === "Employment history" && table.applicationName === "HR Service Delivery");
        setProfileTableId(profileTable?.id ?? "");
        setLifecycleTableId(lifecycleTable?.id ?? "");
        setDocumentTableId(documentTable?.id ?? "");
        setHistoryTableId(historyTable?.id ?? "");
        const records = await fetchRecords(hrCase.id);
        const display = Object.fromEntries(assignees.map((person) => [person.id, person.displayName]));
        if (profileTable && mine) {
          const profiles = await fetchRecords(profileTable.id);
          const own = profiles.find((record) => record.values.opened_for === mine.id);
          const managerName = assignees.find((person) => person.id === own?.values.manager)?.displayName ?? own?.values.manager ?? "";
          setProfile(own ? {
            id: own.id,
            number: own.values.number ?? "",
            department: own.values.department ?? "",
            job: own.values.job ?? "",
            location: own.values.location ?? "",
            startDate: own.values.start_date ?? "",
            manager: managerName,
            status: own.values.status ?? "Active",
          } : null);
        }
        const parentRows = records
          .filter((record) => !record.values.parent)
          .map((record) => {
            const assignedTo = record.values.assigned_to ?? "";
            return {
              id: record.id,
              number: record.values.number ?? "",
              subject: record.values.short_description ?? "",
              state: record.values.state ?? "Open",
              center: record.values.center ?? "",
              openedFor: display[record.values.opened_for ?? ""] ?? "",
              assignedTo,
              assignedToName: assignedTo ? (display[assignedTo] ?? "Assigned") : "",
            };
          });
        setCases(parentRows);
        const openParents = parentRows.filter((row) => row.state !== "Closed");
        if (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT")) {
          const breached = new Set<string>();
          await Promise.all(
            openParents.slice(0, 40).map(async (row) => {
              try {
                const clocks = await fetchClocks(hrCase.id, row.id);
                if (clocks.some((clock) => clock.breachedAt)) {
                  breached.add(row.id);
                }
              } catch {
                // Queue still works without SLA markers.
              }
            }),
          );
          setBreachedIds(breached);
        } else {
          setBreachedIds(new Set());
        }
        const parentCases = records.filter((record) => !record.values.parent);
        setLetterCase(parentCases[0]?.id ?? "");
        if (documentTable) {
          const generated = await fetchRecords(documentTable.id);
          setLetters(generated.map((row) => ({
            id: row.id,
            number: row.values.number ?? "",
            subject: row.values.subject ?? row.values.short_description ?? "",
            body: row.values.body ?? "",
            issueStatus: row.values.issue_status ?? "",
            provider: row.values.provider ?? "",
            envelopeId: row.values.envelope_id ?? "",
          })));
        }
        if (historyTable && mine) {
          const jobs = await fetchRecords(historyTable.id);
          setHistory(jobs.filter((row) => row.values.opened_for === mine.id).map((row) => ({
            id: row.id,
            job: row.values.job ?? "",
            department: row.values.department ?? "",
            startDate: row.values.start_date ?? "",
            endDate: row.values.end_date ?? "",
          })));
        }
        if (templateTable && (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT"))) {
          const published = await fetchRecords(templateTable.id);
          const options = published.map((row) => ({ id: row.id, name: row.values.name ?? "Letter" }));
          setTemplates(options);
          setLetterTemplate(options[0]?.id ?? "");
        }
      })
      .catch((caught: unknown) => {
        setError(caught instanceof Error ? caught.message : "Unable to open HR Service Delivery");
      });
  }, [user]);

  const needle = query.trim().toLowerCase();
  const grouped = useMemo(() => {
    const matching = (services ?? []).filter((service) =>
      `${service.name} ${service.description} ${centerLabel[service.center] ?? service.center}`.toLowerCase().includes(needle),
    );
    const order: string[] = [];
    const byCenter = new Map<string, ServiceCard[]>();
    for (const service of matching) {
      const list = byCenter.get(service.center);
      if (list) {
        list.push(service);
      } else {
        order.push(service.center);
        byCenter.set(service.center, [service]);
      }
    }
    return order.map((center) => ({ center, services: byCenter.get(center) ?? [] }));
  }, [needle, services]);

  const visibleCases = cases.filter((hrCase) => caseFilter === "ALL" || hrCase.state === caseFilter);
  const openCount = cases.filter((hrCase) => hrCase.state !== "Closed").length;

  function choose(service: ServiceCard) {
    setSelected(service);
    setSubject(service.name);
    setDescription("");
    setError(null);
  }

  function caseValues(openedFor: string, center: string, title: string, detail: string, parent?: string) {
    const values: Record<string, string> = {
      opened_for: openedFor,
      center,
      short_description: title,
      description: detail,
      assignment_group: groups[centerGroup[center] ?? ""] ?? "",
    };
    if (!values.assignment_group) {
      delete values.assignment_group;
    }
    if (parent) {
      values.parent = parent;
    }
    return values;
  }

  async function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected || !selfId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const opened = await saveRecord(tableId, caseValues(selfId, selected.center, subject, description));
      navigate(`/tables/${tableId}?open=${opened.id}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to open the case");
      setSubmitting(false);
    }
  }

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const person = people.find((item) => item.id === employee);
    if (!person || !profileTableId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const values: Record<string, string> = {
        opened_for: person.id,
        short_description: person.displayName,
        department,
        job,
        location,
        start_date: startDate,
        status,
        assignment_group: groups["HR General"] ?? "",
      };
      if (manager) {
        values.manager = manager;
      }
      if (!values.assignment_group) {
        delete values.assignment_group;
      }
      const saved = await saveRecord(profileTableId, values);
      if (person.id === selfId) {
        setProfile({
          id: saved.id,
          number: saved.values.number ?? "",
          department,
          job,
          location,
          startDate,
          manager: people.find((item) => item.id === manager)?.displayName ?? "",
          status,
        });
      }
      setNotice(`Profile ${saved.values.number ?? ""} opened for ${person.displayName}.`);
      setSubmitting(false);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to open the profile");
      setSubmitting(false);
    }
  }

  async function startLifecycle(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const person = people.find((item) => item.id === employee);
    if (!person || !lifecycleTableId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const values: Record<string, string> = {
        opened_for: person.id,
        event: lifecycleEvent,
        short_description: `${lifecycleEvent} for ${person.displayName}`,
        description: `${lifecycleEvent} for ${person.displayName}`,
        assignment_group: groups["HR General"] ?? "",
      };
      if (nextJob) {
        values.job = nextJob;
      }
      if (nextDepartment) {
        values.department = nextDepartment;
      }
      if (nextLocation) {
        values.location = nextLocation;
      }
      if (nextStart) {
        values.start_date = nextStart;
      }
      if (!values.assignment_group) {
        delete values.assignment_group;
      }
      const saved = await saveRecord(lifecycleTableId, values);
      const rows = await fetchRecords(tableId);
      const opened = rows.filter((row) => row.values.parent === saved.id).length;
      if (historyTableId) {
        const jobs = await fetchRecords(historyTableId);
        setHistory(jobs.filter((row) => row.values.opened_for === selfId).map((row) => ({
          id: row.id,
          job: row.values.job ?? "",
          department: row.values.department ?? "",
          startDate: row.values.start_date ?? "",
          endDate: row.values.end_date ?? "",
        })));
      }
      if (profileTableId && person.id === selfId) {
        const profiles = await fetchRecords(profileTableId);
        const own = profiles.find((record) => record.values.opened_for === selfId);
        if (own) {
          setProfile({
            id: own.id,
            number: own.values.number ?? "",
            department: own.values.department ?? "",
            job: own.values.job ?? "",
            location: own.values.location ?? "",
            startDate: own.values.start_date ?? "",
            manager: people.find((item) => item.id === own.values.manager)?.displayName ?? own.values.manager ?? "",
            status: own.values.status ?? "Active",
          });
        }
      }
      setNotice(`${lifecycleEvent} opened ${opened} HR cases for ${person.displayName}.`);
      setSubmitting(false);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to start the lifecycle event");
      setSubmitting(false);
    }
  }

  async function generateLetter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!letterCase || !letterTemplate) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const saved = await generateDocument(tableId, letterCase, letterTemplate);
      setLetters((current) => [
        {
          id: saved.id,
          number: saved.values.number ?? "",
          subject: saved.values.subject ?? "",
          body: saved.values.body ?? "",
          issueStatus: saved.values.issue_status ?? "",
          provider: saved.values.provider ?? "",
          envelopeId: saved.values.envelope_id ?? "",
        },
        ...current,
      ]);
      setNotice(`Letter ${saved.values.number ?? ""} is ready.`);
      setSubmitting(false);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to generate the letter");
      setSubmitting(false);
    }
  }

  async function beginOnboarding(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const person = people.find((item) => item.id === employee);
    if (!person || !lifecycleTableId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const values: Record<string, string> = {
        opened_for: person.id,
        event: "Hire",
        short_description: `Hire for ${person.displayName}`,
        description: `Hire journey for ${person.displayName}`,
        assignment_group: groups["HR General"] ?? "",
      };
      if (!values.assignment_group) {
        delete values.assignment_group;
      }
      const saved = await saveRecord(lifecycleTableId, values);
      setNotice(`Hire journey opened for ${person.displayName}.`);
      navigate(`/tables/${lifecycleTableId}?open=${saved.id}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to start onboarding");
      setSubmitting(false);
    }
  }

  return (
    <AppShell>
      <section className="panel mb-3" data-hrsd-use-cases="true">
        <h2 className="h5 mb-2">HR Service Catalog &amp; Employee Use Cases</h2>
        <div className="row g-2">
          {HRSD_USE_CASES.map((uc) => (
            <div className="col-md-4 col-lg-3" key={uc.name}>
              <button
                type="button"
                className="btn btn-outline-secondary btn-sm w-100 text-start h-100 p-2"
                onClick={() => {
                  setSubject(`${uc.name}: `);
                  const match = services?.find((s) => s.name.toLowerCase().includes(uc.name.toLowerCase()));
                  if (match) setSelected(match);
                }}
              >
                <div className="fw-semibold text-dark">{uc.name}</div>
                <div className="small text-secondary">{uc.summary}</div>
              </button>
            </div>
          ))}
        </div>
      </section>
      {missing ? (
        <section className="empty-panel">
          <h1 className="h5">HR Service Delivery is not installed</h1>
          <p className="mb-0 text-secondary">The client admin installs it from the application list.</p>
        </section>
      ) : null}
      {!services && !missing && !error ? <p className="page-status">Loading HR Service Delivery…</p> : null}
      {services ? (
        <>
          <div className="list-banner hr-banner">
            <div className="sn-list-title">
              <div>
                <p className="eyebrow">{staff ? "HR Agent" : "Self-Service"}</p>
                <h1>{staff ? "HR Agent home" : "HR Service Delivery"}</h1>
              </div>
              <span className="sn-count">{openCount} open</span>
            </div>
            <p className="hr-banner-note">
              {staff
                ? "Work queues by assignee, center, and reply SLA. Studio and Admin stay in the main nav."
                : "Request a service, read your profile, or open a letter prepared from your case."}
            </p>
            {staff ? (
              <div className="hr-agent-actions">
                <button
                  className={`btn btn-sm ${showServices ? "btn-outline-secondary" : "btn-accent"}`}
                  type="button"
                  onClick={() => setShowServices(false)}
                >
                  Queues
                </button>
                <button
                  className={`btn btn-sm ${showServices ? "btn-accent" : "btn-outline-secondary"}`}
                  type="button"
                  onClick={() => setShowServices(true)}
                >
                  Services
                </button>
                <Link className="btn btn-outline-secondary btn-sm" to="/journeys">Journeys</Link>
              </div>
            ) : null}
          </div>
          {error ? <div className="alert alert-danger">{error}</div> : null}
          {notice ? <div className="alert alert-success">{notice}</div> : null}
          <div className="hr-workspace">
            {staff && !showServices ? (
              <HrAgentQueues
                tableId={tableId}
                cases={cases}
                selfId={selfId}
                breachedIds={breachedIds}
                queue={agentQueue}
                onQueue={setAgentQueue}
              />
            ) : (
            <section className="hr-panel" aria-label="Service catalog">
              {selected ? (
                <form onSubmit={submitRequest}>
                  <button className="btn btn-link p-0 mb-2" type="button" onClick={() => setSelected(null)}>
                    All services
                  </button>
                  <h2>{selected.name}</h2>
                  <p className="text-secondary">{selected.description}</p>
                  <div className="hr-meta">
                    <span className="status-pill">{centerLabel[selected.center] ?? selected.center}</span>
                    {selected.restricted ? <span className="status-pill hr-confidential">Confidential</span> : null}
                  </div>
                  <label className="form-label" htmlFor="hr-subject">Subject</label>
                  <input id="hr-subject" className="form-control mb-3" value={subject} onChange={(event) => setSubject(event.target.value)} required />
                  <label className="form-label" htmlFor="hr-description">What do you need?</label>
                  <textarea
                    id="hr-description"
                    className="form-control mb-3"
                    rows={4}
                    value={description}
                    onChange={(event) => setDescription(event.target.value)}
                    required
                  />
                  <button className="btn btn-accent" type="submit" disabled={submitting || !selfId}>
                    {submitting ? "Opening…" : "Open case"}
                  </button>
                </form>
              ) : (
                <>
                  <div className="hr-panel-head">
                    <h2>Request a service</h2>
                    <input
                      className="form-control form-control-sm"
                      type="search"
                      placeholder="Search services"
                      aria-label="Search services"
                      value={query}
                      onChange={(event) => setQuery(event.target.value)}
                    />
                  </div>
                  {grouped.length === 0 ? (
                    <p className="text-secondary mb-0">No service matches “{query.trim()}”.</p>
                  ) : null}
                  {grouped.map((group) => (
                    <div className="hr-group" key={group.center}>
                      <h3>{centerLabel[group.center] ?? group.center}</h3>
                      <ul>
                        {group.services.map((service) => (
                          <li key={service.id}>
                            <button type="button" onClick={() => choose(service)}>
                              <span className="hr-service-mark" aria-hidden="true">{service.name.slice(0, 1)}</span>
                              <span className="hr-service-copy">
                                <strong>{service.name}</strong>
                                <span>{service.description}</span>
                              </span>
                              {service.restricted ? <span className="status-pill hr-confidential">Confidential</span> : null}
                            </button>
                          </li>
                        ))}
                      </ul>
                    </div>
                  ))}
                </>
              )}
            </section>
            )}
            <aside className="hr-side">
              <section className="hr-panel" aria-label="Employee profile">
                <h2>Profile</h2>
                {profile ? (
                  <>
                    <p className="hr-case-number">{profile.number}</p>
                    <p className="mb-1"><strong>{profile.job}</strong> · {profile.department}</p>
                    <p className="text-secondary mb-0">{profile.location || "No location"} · Starts {profile.startDate} · {profile.status}{profile.manager ? ` · Manager ${profile.manager}` : ""}</p>
                    <Link to={`/tables/${profileTableId}?open=${profile.id}`}>Open the profile</Link>
                    {history.length > 0 ? (
                      <ul className="hr-cases mt-3">
                        {history.map((line) => (
                          <li key={line.id}>
                            <strong>{line.job}</strong>
                            <span className="hr-case-for">{line.department} · {line.startDate}{line.endDate ? ` – ${line.endDate}` : " · current"}</span>
                          </li>
                        ))}
                      </ul>
                    ) : null}
                  </>
                ) : (
                  <p className="text-secondary mb-0">HR has not opened a profile for you yet.</p>
                )}
              </section>
              {documentTableId ? (
                <section className="hr-panel" aria-label="Letters">
                  <h2>Letters <span className="sn-count">{letters.length}</span></h2>
                  {letters.length === 0 ? (
                    <p className="text-secondary mb-0">No letters yet.</p>
                  ) : (
                    <ul className="hr-cases">
                      {letters.map((letter) => (
                        <li key={letter.id}>
                          <Link to={`/tables/${documentTableId}?open=${letter.id}`}>
                            <span className="hr-case-number">{letter.number}</span>
                            <strong>{letter.subject}</strong>
                          </Link>
                          <div className="d-flex flex-wrap gap-2 align-items-center mt-1">
                            {letter.issueStatus ? (
                              <span className={`status-pill ${letter.issueStatus === "Signed" ? "hr-state-open" : ""}`}>
                                {letter.issueStatus}
                              </span>
                            ) : null}
                            {letter.provider ? <span className="text-secondary small">{letter.provider}</span> : null}
                          </div>
                          {letter.body ? <p className="text-secondary mb-0">{letter.body}</p> : null}
                          <div className="d-flex flex-wrap gap-2 mt-2">
                            <button
                              type="button"
                              className="btn btn-sm btn-outline-secondary"
                              onClick={() => {
                                openLetterPrint(documentTableId, letter.id).catch((caught: unknown) => {
                                  setError(caught instanceof Error ? caught.message : "Unable to print the letter");
                                });
                              }}
                            >
                              Print / PDF
                            </button>
                            {staff && (letter.issueStatus === "Issued" || letter.issueStatus === "Sent for signature") ? (
                              <button
                                type="button"
                                className="btn btn-sm btn-accent"
                                disabled={submitting}
                                onClick={() => {
                                  setSubmitting(true);
                                  setError(null);
                                  sendLetterForSignature(letter.id)
                                    .then((result) => {
                                      setLetters((current) => current.map((row) => (
                                        row.id === letter.id
                                          ? {
                                            ...row,
                                            issueStatus: result.issueStatus,
                                            provider: result.provider,
                                            envelopeId: result.envelopeId,
                                          }
                                          : row
                                      )));
                                      const path = result.outbound && typeof result.outbound.path === "string"
                                        ? ` → ${result.outbound.path}`
                                        : "";
                                      setNotice(`Sent for signature (${result.provider})${path}`);
                                    })
                                    .catch((caught: unknown) => {
                                      setError(caught instanceof Error ? caught.message : "Unable to send for signature");
                                    })
                                    .finally(() => setSubmitting(false));
                                }}
                              >
                                {letter.issueStatus === "Sent for signature" ? "Resend e-sign" : "Send for e-sign"}
                              </button>
                            ) : null}
                            {staff && letter.issueStatus === "Sent for signature" && letter.envelopeId ? (
                              <button
                                type="button"
                                className="btn btn-sm btn-outline-secondary"
                                disabled={submitting}
                                onClick={() => {
                                  setSubmitting(true);
                                  setError(null);
                                  completeEsignCallback({ envelopeId: letter.envelopeId, status: "Signed" })
                                    .then((result) => {
                                      setLetters((current) => current.map((row) => (
                                        row.id === letter.id
                                          ? {
                                            ...row,
                                            issueStatus: result.issueStatus,
                                            provider: result.provider || row.provider,
                                            envelopeId: result.envelopeId,
                                          }
                                          : row
                                      )));
                                      setNotice("Letter marked Signed (stub callback)");
                                    })
                                    .catch((caught: unknown) => {
                                      setError(caught instanceof Error ? caught.message : "Unable to complete signature");
                                    })
                                    .finally(() => setSubmitting(false));
                                }}
                              >
                                Mark signed (stub)
                              </button>
                            ) : null}
                            {!staff && letter.issueStatus === "Signed" ? (
                              <span className="text-secondary small">Signed — you can print a copy</span>
                            ) : null}
                            {!staff && letter.issueStatus === "Sent for signature" ? (
                              <span className="text-secondary small">Awaiting your signature</span>
                            ) : null}
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </section>
              ) : null}
              <section className="hr-panel" aria-label="Cases">
                <div className="hr-panel-head">
                  <h2>Cases <span className="sn-count">{cases.length}</span></h2>
                </div>
                <div className="hr-filters" role="tablist" aria-label="Filter cases by state">
                  {stateFilters.map((state) => (
                    <button
                      key={state}
                      type="button"
                      role="tab"
                      aria-selected={caseFilter === state}
                      className={caseFilter === state ? "is-active" : undefined}
                      onClick={() => setCaseFilter(state)}
                    >
                      {state === "ALL" ? "All" : state}
                    </button>
                  ))}
                </div>
                {visibleCases.length === 0 ? (
                  <p className="text-secondary mb-0">{cases.length === 0 ? "No cases yet." : "No cases in this state."}</p>
                ) : (
                  <ul className="hr-cases">
                    {visibleCases.map((hrCase) => (
                      <li key={hrCase.id}>
                        <Link to={`/tables/${tableId}?open=${hrCase.id}`}>
                          <span className="hr-case-top">
                            <span className="hr-case-number">{hrCase.number}</span>
                            <span className={`status-pill hr-state-${hrCase.state.toLowerCase().replaceAll(" ", "_")}`}>{hrCase.state}</span>
                          </span>
                          <strong>{hrCase.subject}</strong>
                          <span className="hr-case-for">{hrCase.openedFor}{hrCase.center ? ` · ${centerLabel[hrCase.center] ?? hrCase.center}` : ""}</span>
                        </Link>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
              {staff ? (
                <form className="hr-panel" onSubmit={saveProfile}>
                  <h2>Open a profile</h2>
                  <p className="text-secondary">One profile for the person. It stays linked to their sign-in account.</p>
                  <label className="form-label" htmlFor="hr-profile-person">Employee</label>
                  <select id="hr-profile-person" className="form-select mb-3" value={employee} onChange={(event) => setEmployee(event.target.value)} required>
                    {people.map((person) => (
                      <option key={person.id} value={person.id}>{person.displayName}</option>
                    ))}
                  </select>
                  <label className="form-label" htmlFor="hr-department">Department</label>
                  <input id="hr-department" className="form-control mb-3" value={department} onChange={(event) => setDepartment(event.target.value)} required />
                  <label className="form-label" htmlFor="hr-job">Job</label>
                  <input id="hr-job" className="form-control mb-3" value={job} onChange={(event) => setJob(event.target.value)} required />
                  <label className="form-label" htmlFor="hr-location">Location</label>
                  <input id="hr-location" className="form-control mb-3" value={location} onChange={(event) => setLocation(event.target.value)} />
                  <label className="form-label" htmlFor="hr-start">Start date</label>
                  <input id="hr-start" className="form-control mb-3" type="date" value={startDate} onChange={(event) => setStartDate(event.target.value)} required />
                  <label className="form-label" htmlFor="hr-manager">Manager</label>
                  <select id="hr-manager" className="form-select mb-3" value={manager} onChange={(event) => setManager(event.target.value)}>
                    <option value="">No manager</option>
                    {people.map((person) => (
                      <option key={person.id} value={person.id}>{person.displayName}</option>
                    ))}
                  </select>
                  <label className="form-label" htmlFor="hr-status">Status</label>
                  <select id="hr-status" className="form-select mb-3" value={status} onChange={(event) => setStatus(event.target.value)}>
                    <option>Active</option>
                    <option>On leave</option>
                    <option>Offboarded</option>
                  </select>
                  <button className="btn btn-accent" type="submit" disabled={submitting || !profileTableId}>Open profile</button>
                </form>
              ) : null}
              {staff ? (
                <form className="hr-panel" onSubmit={startLifecycle}>
                  <h2>Lifecycle event</h2>
                  <p className="text-secondary">Hire, transfer, leave, or offboarding opens the HR cases for that event.</p>
                  <label className="form-label" htmlFor="hr-life-person">Employee</label>
                  <select id="hr-life-person" className="form-select mb-3" value={employee} onChange={(event) => setEmployee(event.target.value)} required>
                    {people.map((person) => (
                      <option key={person.id} value={person.id}>{person.displayName}</option>
                    ))}
                  </select>
                  <label className="form-label" htmlFor="hr-life-event">Event</label>
                  <select id="hr-life-event" className="form-select mb-3" value={lifecycleEvent} onChange={(event) => setLifecycleEvent(event.target.value as (typeof lifecycleEvents)[number])}>
                    {lifecycleEvents.map((kind) => (
                      <option key={kind} value={kind}>{kind}</option>
                    ))}
                  </select>
                  {lifecycleEvent === "Hire" || lifecycleEvent === "Transfer" ? (
                    <>
                      <label className="form-label" htmlFor="hr-next-job">Job</label>
                      <input id="hr-next-job" className="form-control mb-3" value={nextJob} onChange={(event) => setNextJob(event.target.value)} />
                      <label className="form-label" htmlFor="hr-next-department">Department</label>
                      <input id="hr-next-department" className="form-control mb-3" value={nextDepartment} onChange={(event) => setNextDepartment(event.target.value)} />
                      <label className="form-label" htmlFor="hr-next-location">Location</label>
                      <input id="hr-next-location" className="form-control mb-3" value={nextLocation} onChange={(event) => setNextLocation(event.target.value)} />
                      <label className="form-label" htmlFor="hr-next-start">Start date</label>
                      <input id="hr-next-start" className="form-control mb-3" type="date" value={nextStart} onChange={(event) => setNextStart(event.target.value)} />
                    </>
                  ) : null}
                  <button className="btn btn-accent" type="submit" disabled={submitting || !lifecycleTableId}>Start event</button>
                </form>
              ) : null}
              {staff && documentTableId ? (
                <form className="hr-panel" onSubmit={generateLetter}>
                  <h2>Generate a letter</h2>
                  <p className="text-secondary">The letter uses the case and the employee profile.</p>
                  <label className="form-label" htmlFor="hr-letter-case">Case</label>
                  <select id="hr-letter-case" className="form-select mb-3" value={letterCase} onChange={(event) => setLetterCase(event.target.value)} required>
                    {cases.map((hrCase) => (
                      <option key={hrCase.id} value={hrCase.id}>{hrCase.number} · {hrCase.subject}</option>
                    ))}
                  </select>
                  <label className="form-label" htmlFor="hr-letter-template">Template</label>
                  <select id="hr-letter-template" className="form-select mb-3" value={letterTemplate} onChange={(event) => setLetterTemplate(event.target.value)} required>
                    {templates.map((template) => (
                      <option key={template.id} value={template.id}>{template.name}</option>
                    ))}
                  </select>
                  <button className="btn btn-accent" type="submit" disabled={submitting || cases.length === 0 || templates.length === 0}>
                    Generate letter
                  </button>
                </form>
              ) : null}
              {staff ? (
                <form className="hr-panel" onSubmit={beginOnboarding}>
                  <h2>Start hire journey</h2>
                  <p className="text-secondary">Opens a Hire lifecycle and the OOTB checklist (HR, payroll, IT, facilities, manager).</p>
                  <label className="form-label" htmlFor="hr-employee">Employee</label>
                  <select id="hr-employee" className="form-select mb-3" value={employee} onChange={(event) => setEmployee(event.target.value)} required>
                    {people.map((person) => (
                      <option key={person.id} value={person.id}>{person.displayName}</option>
                    ))}
                  </select>
                  <button className="btn btn-accent" type="submit" disabled={submitting || people.length === 0 || !lifecycleTableId}>
                    {submitting ? "Starting…" : "Start hire journey"}
                  </button>
                </form>
              ) : null}
            </aside>
          </div>
        </>
      ) : null}
    </AppShell>
  );
}
