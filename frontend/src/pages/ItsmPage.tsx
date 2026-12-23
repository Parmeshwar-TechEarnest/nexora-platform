import { useEffect, useState } from "react";
import {
  cabApproveChange,
  createItsmChange,
  createItsmOnCall,
  createItsmProblem,
  fetchItsmChanges,
  fetchItsmOnCall,
  fetchItsmProblems,
} from "../api";
import type { ItsmChangeRecord, ItsmOnCallRecord, ItsmProblemRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function ItsmPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const [changes, setChanges] = useState<ItsmChangeRecord[]>([]);
  const [problems, setProblems] = useState<ItsmProblemRecord[]>([]);
  const [shifts, setShifts] = useState<ItsmOnCallRecord[]>([]);

  const [chgDesc, setChgDesc] = useState("");
  const [chgRisk, setChgRisk] = useState("MEDIUM");
  const [chgPlan, setChgPlan] = useState("");

  const [prbDesc, setPrbDesc] = useState("");
  const [prbRoot, setPrbRoot] = useState("");
  const [prbWorkaround, setPrbWorkaround] = useState("");
  const [prbKnown, setPrbKnown] = useState(false);

  const [ocTeam, setOcTeam] = useState("");
  const [ocPrimary, setOcPrimary] = useState("");
  const [ocBackup, setOcBackup] = useState("");
  const [ocWindow] = useState("24x7");

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [c, p, s] = await Promise.all([fetchItsmChanges(), fetchItsmProblems(), fetchItsmOnCall()]);
    setChanges(c);
    setProblems(p);
    setShifts(s);
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load ITSM data"));
  }, []);

  async function runAction(fn: () => Promise<unknown>) {
    setBusy(true);
    setError(null);
    try {
      await fn();
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Action failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">ITSM Operations (ITSM-1…5)</h1>
        <p className="text-secondary small mb-0">Change &amp; CAB approvals, Problem &amp; Known Error management, and On-Call schedules.</p>
      </div>

      <div className="studio-grid mb-3">
        <section className="panel">
          <h2 className="h5">1. Change Management &amp; CAB (ITSM-3)</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Change short description" value={chgDesc} onChange={(e) => setChgDesc(e.target.value)} />
          <div className="row g-2 mb-2">
            <div className="col-md-4">
              <select className="form-select form-select-sm" value={chgRisk} onChange={(e) => setChgRisk(e.target.value)}>
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
              </select>
            </div>
            <div className="col-md-8">
              <input className="form-control form-control-sm" placeholder="Implementation plan" value={chgPlan} onChange={(e) => setChgPlan(e.target.value)} />
            </div>
          </div>
          <button
            type="button"
            className="btn btn-accent btn-sm mb-3"
            disabled={busy || !chgDesc.trim()}
            onClick={() => void runAction(async () => {
              await createItsmChange({ shortDescription: chgDesc, risk: chgRisk, implementationPlan: chgPlan });
              setChgDesc("");
              setChgPlan("");
            })}
          >
            Submit Change
          </button>
          <div className="list-group">
            {changes.slice(0, 6).map((c) => (
              <div key={c.id} className="list-group-item small d-flex justify-content-between align-items-center">
                <div>
                  <strong>{c.number}</strong> · {c.shortDescription} <span className="badge text-bg-light">{c.risk}</span> <span className="badge text-bg-secondary">{c.state}</span>
                  {c.cabApprovedBy ? <div className="text-secondary">CAB approved by {c.cabApprovedBy}</div> : null}
                </div>
                {isAdmin && c.state === "CAB_APPROVAL" ? (
                  <button type="button" className="btn btn-outline-success btn-sm" onClick={() => void runAction(() => cabApproveChange(c.id))}>
                    CAB Approve
                  </button>
                ) : null}
              </div>
            ))}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">2. Problem &amp; Known Errors (ITSM-2)</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Problem summary" value={prbDesc} onChange={(e) => setPrbDesc(e.target.value)} />
          <input className="form-control form-control-sm mb-2" placeholder="Root cause" value={prbRoot} onChange={(e) => setPrbRoot(e.target.value)} />
          <input className="form-control form-control-sm mb-2" placeholder="Workaround" value={prbWorkaround} onChange={(e) => setPrbWorkaround(e.target.value)} />
          <div className="form-check mb-2">
            <input id="prb-ke" type="checkbox" className="form-check-input" checked={prbKnown} onChange={(e) => setPrbKnown(e.target.checked)} />
            <label className="form-check-label small" htmlFor="prb-ke">Mark as Known Error</label>
          </div>
          <button
            type="button"
            className="btn btn-outline-primary btn-sm mb-3"
            disabled={busy || !prbDesc.trim()}
            onClick={() => void runAction(async () => {
              await createItsmProblem({ shortDescription: prbDesc, rootCause: prbRoot, workaround: prbWorkaround, knownError: prbKnown });
              setPrbDesc("");
              setPrbRoot("");
              setPrbWorkaround("");
              setPrbKnown(false);
            })}
          >
            Log Problem
          </button>
          <div className="list-group">
            {problems.slice(0, 6).map((p) => (
              <div key={p.id} className="list-group-item small">
                <strong>{p.number}</strong> · {p.shortDescription}{" "}
                {p.knownError ? <span className="badge text-bg-warning">Known Error</span> : null}
                {p.workaround ? <div className="text-secondary">Workaround: {p.workaround}</div> : null}
              </div>
            ))}
          </div>
        </section>
      </div>

      <section className="panel">
        <h2 className="h5">3. On-Call Schedules (ITSM-4)</h2>
        <div className="row g-2 mb-2">
          <div className="col-md-3">
            <input className="form-control form-control-sm" placeholder="Team (e.g. Network)" value={ocTeam} onChange={(e) => setOcTeam(e.target.value)} />
          </div>
          <div className="col-md-3">
            <input className="form-control form-control-sm" placeholder="Primary agent" value={ocPrimary} onChange={(e) => setOcPrimary(e.target.value)} />
          </div>
          <div className="col-md-3">
            <input className="form-control form-control-sm" placeholder="Backup agent" value={ocBackup} onChange={(e) => setOcBackup(e.target.value)} />
          </div>
          <div className="col-md-3">
            <button
              type="button"
              className="btn btn-accent btn-sm w-100"
              disabled={busy || !ocTeam.trim() || !ocPrimary.trim()}
              onClick={() => void runAction(async () => {
                await createItsmOnCall({ teamName: ocTeam, primaryAgent: ocPrimary, backupAgent: ocBackup, shiftWindow: ocWindow });
                setOcTeam("");
                setOcPrimary("");
                setOcBackup("");
              })}
            >
              Add On-Call Shift
            </button>
          </div>
        </div>
        <div className="list-group">
          {shifts.map((s) => (
            <div key={s.id} className="list-group-item small">
              <strong>{s.teamName}</strong> · Primary: {s.primaryAgent} {s.backupAgent ? `· Backup: ${s.backupAgent}` : ""} ({s.shiftWindow})
            </div>
          ))}
        </div>
      </section>
    </AppShell>
  );
}
