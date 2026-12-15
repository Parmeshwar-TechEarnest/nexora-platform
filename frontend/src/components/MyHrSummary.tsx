import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { fetchAssignees, fetchRecords, fetchTables, openLetterPrint } from "../api";
import { useAuth } from "../auth";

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

type CaseRow = {
  id: string;
  number: string;
  subject: string;
  state: string;
  center: string;
  parent: string | null;
  children: CaseRow[];
};

type LetterRow = {
  id: string;
  number: string;
  subject: string;
  issueStatus: string;
  provider: string;
};

type PayslipRow = {
  id: string;
  number: string;
  summary: string;
  status: string;
  gross: string;
  net: string;
};

const centerLabel: Record<string, string> = {
  General: "General HR",
  Payroll: "Payroll",
  "Employee relations": "Employee relations",
};

export function MyHrSummary() {
  const { user } = useAuth();
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [caseTableId, setCaseTableId] = useState("");
  const [profileTableId, setProfileTableId] = useState("");
  const [documentTableId, setDocumentTableId] = useState("");
  const [payslipTableId, setPayslipTableId] = useState("");
  const [profile, setProfile] = useState<ProfileCard | null>(null);
  const [history, setHistory] = useState<HistoryRow[]>([]);
  const [cases, setCases] = useState<CaseRow[]>([]);
  const [letters, setLetters] = useState<LetterRow[]>([]);
  const [payslips, setPayslips] = useState<PayslipRow[]>([]);

  useEffect(() => {
    if (!user) {
      return;
    }
    Promise.all([fetchTables(), fetchAssignees()])
      .then(async ([tables, assignees]) => {
        const hrCase = tables.find((table) => table.label === "HR case" && table.applicationName === "HR Service Delivery");
        if (!hrCase) {
          setMissing(true);
          return;
        }
        const mine = assignees.find((person) => person.username === user.username);
        const profileTable = tables.find((table) => table.label === "Employee profile" && table.applicationName === "HR Service Delivery");
        const historyTable = tables.find((table) => table.label === "Employment history" && table.applicationName === "HR Service Delivery");
        const documentTable = tables.find((table) => table.label === "Generated document" && table.applicationName === "HR Service Delivery");
        const payslipTable = tables.find((table) => table.label === "Payslip" && table.applicationName === "Payroll engine");
        setCaseTableId(hrCase.id);
        setProfileTableId(profileTable?.id ?? "");
        setDocumentTableId(documentTable?.id ?? "");
        setPayslipTableId(payslipTable?.id ?? "");

        const records = await fetchRecords(hrCase.id);
        const byId = new Map<string, CaseRow>();
        for (const record of records) {
          byId.set(record.id, {
            id: record.id,
            number: record.values.number ?? "",
            subject: record.values.short_description ?? "",
            state: record.values.state ?? "Open",
            center: record.values.center ?? "",
            parent: record.values.parent || null,
            children: [],
          });
        }
        const roots: CaseRow[] = [];
        for (const row of byId.values()) {
          if (row.parent && byId.has(row.parent)) {
            byId.get(row.parent)!.children.push(row);
          } else if (!row.parent) {
            roots.push(row);
          } else {
            roots.push(row);
          }
        }
        setCases(roots);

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

        if (documentTable) {
          const generated = await fetchRecords(documentTable.id);
          const mineId = mine?.id ?? "";
          setLetters(generated
            .filter((row) => !mineId || !row.values.opened_for || row.values.opened_for === mineId)
            .map((row) => ({
              id: row.id,
              number: row.values.number ?? "",
              subject: row.values.subject ?? row.values.short_description ?? "",
              issueStatus: row.values.issue_status ?? "",
              provider: row.values.provider ?? "",
            })));
        }

        if (payslipTable) {
          const slips = await fetchRecords(payslipTable.id);
          setPayslips(slips.map((row) => ({
            id: row.id,
            number: row.values.number ?? "",
            summary: row.values.short_description ?? "Payslip",
            status: row.values.status ?? "",
            gross: row.values.gross_amount ?? "",
            net: row.values.net_amount ?? "",
          })));
        }
      })
      .catch((caught: unknown) => {
        setError(caught instanceof Error ? caught.message : "Unable to load My HR");
      });
  }, [user]);

  if (missing) {
    return (
      <section className="empty-panel">
        <h2 className="h5">HR is not installed</h2>
        <p className="mb-0 text-secondary">Ask an admin to install HR Service Delivery on this instance.</p>
      </section>
    );
  }

  const openCount = cases.filter((row) => row.state !== "Closed").length;

  return (
    <div className="my-hr">
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="portal-section">
        <h2>My profile</h2>
        {profile && profileTableId ? (
          <div className="portal-card mb-0">
            <p className="mb-1"><span className="status-pill">{profile.number}</span></p>
            <p className="mb-1"><strong>{profile.job || "Role not set"}</strong>{profile.department ? ` · ${profile.department}` : ""}</p>
            <p className="text-secondary mb-2">
              {profile.location || "No location"}
              {profile.startDate ? ` · Starts ${profile.startDate}` : ""}
              {` · ${profile.status}`}
              {profile.manager ? ` · Manager ${profile.manager}` : ""}
            </p>
            <Link to={`/tables/${profileTableId}?open=${profile.id}`}>Open profile</Link>
          </div>
        ) : (
          <p className="text-secondary mb-0">HR has not opened a profile for you yet.</p>
        )}
      </section>

      <section className="portal-section">
        <h2>Job history <span className="sn-count">{history.length}</span></h2>
        {history.length === 0 ? (
          <p className="text-secondary mb-0">No employment history yet.</p>
        ) : (
          <ul className="portal-card mb-0">
            {history.map((line) => (
              <li key={line.id}>
                <strong>{line.job}</strong>
                <span className="portal-request-summary">
                  {line.department} · {line.startDate}{line.endDate ? ` – ${line.endDate}` : " · current"}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="portal-section">
        <h2>My HR cases <span className="sn-count">{openCount}</span></h2>
        {cases.length === 0 ? (
          <p className="text-secondary mb-0">You have no HR cases yet. Request a service from Home.</p>
        ) : (
          <ul className="portal-card mb-0">
            {cases.map((hrCase) => (
              <li key={hrCase.id}>
                {caseTableId ? (
                  <Link to={`/tables/${caseTableId}?open=${hrCase.id}`}>
                    <strong>{hrCase.number}</strong> {hrCase.subject}
                  </Link>
                ) : (
                  <strong>{hrCase.number}</strong>
                )}
                <span className="portal-request-summary">
                  {hrCase.center ? `${centerLabel[hrCase.center] ?? hrCase.center} · ` : ""}
                  {hrCase.state}
                  {hrCase.children.length > 0 ? ` · ${hrCase.children.length} related tasks` : ""}
                </span>
                {hrCase.children.length > 0 && caseTableId ? (
                  <ul className="mt-2 mb-0">
                    {hrCase.children.map((child) => (
                      <li key={child.id}>
                        <Link to={`/tables/${caseTableId}?open=${child.id}`}>
                          {child.number} {child.subject}
                        </Link>
                        <span className="status-pill ms-2">{child.state}</span>
                      </li>
                    ))}
                  </ul>
                ) : null}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="portal-section">
        <h2>Letters <span className="sn-count">{letters.length}</span></h2>
        {letters.length === 0 ? (
          <p className="text-secondary mb-0">No letters yet.</p>
        ) : (
          <ul className="portal-card mb-0">
            {letters.map((letter) => (
              <li key={letter.id}>
                <div className="d-flex flex-wrap align-items-center gap-2">
                  {documentTableId ? (
                    <Link to={`/tables/${documentTableId}?open=${letter.id}`}>
                      <strong>{letter.number}</strong> {letter.subject}
                    </Link>
                  ) : (
                    <strong>{letter.number} {letter.subject}</strong>
                  )}
                  {letter.issueStatus ? (
                    <span className={`status-pill ${letter.issueStatus === "Signed" ? "hr-state-open" : ""}`}>
                      {letter.issueStatus}
                    </span>
                  ) : null}
                </div>
                {letter.issueStatus === "Signed" ? (
                  <p className="portal-request-summary mb-1">Signed{letter.provider ? ` via ${letter.provider}` : ""} — you can print a copy.</p>
                ) : null}
                {letter.issueStatus === "Sent for signature" ? (
                  <p className="portal-request-summary mb-1">Awaiting your signature{letter.provider ? ` (${letter.provider})` : ""}.</p>
                ) : null}
                {documentTableId ? (
                  <button
                    type="button"
                    className="btn btn-sm btn-outline-secondary mt-1"
                    onClick={() => {
                      openLetterPrint(documentTableId, letter.id).catch((caught: unknown) => {
                        setError(caught instanceof Error ? caught.message : "Unable to print the letter");
                      });
                    }}
                  >
                    Print
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        )}
      </section>

      {payslipTableId ? (
        <section className="portal-section">
          <h2>Payslips <span className="sn-count">{payslips.length}</span></h2>
          {payslips.length === 0 ? (
            <p className="text-secondary mb-0">No payslips yet.</p>
          ) : (
            <ul className="portal-card mb-0">
              {payslips.map((slip) => (
                <li key={slip.id}>
                  <Link to={`/tables/${payslipTableId}?open=${slip.id}`}>
                    <strong>{slip.number}</strong> {slip.summary}
                  </Link>
                  <p className="portal-request-summary mb-0">
                    {slip.status || "Issued"}
                    {slip.gross ? ` · gross ${slip.gross}` : ""}
                    {slip.net ? ` · net ${slip.net}` : ""}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </section>
      ) : null}
    </div>
  );
}
