import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import { createAtfSuite, fetchAtfSuites, fetchTables, runAtfSuite } from "../api";
import type { AtfSuiteRecord, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function AtfPage() {
  const { user } = useAuth();
  const [suites, setSuites] = useState<AtfSuiteRecord[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [name, setName] = useState("");
  const [tableId, setTableId] = useState("");
  const [minRecords, setMinRecords] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [s, t] = await Promise.all([fetchAtfSuites(), fetchTables()]);
    setSuites(s);
    setTables(t);
    if (!tableId && t.length > 0) setTableId(t[0].id);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") return;
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load ATF suites"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleCreate() {
    if (!name.trim() || !tableId) return;
    setBusy(true);
    setError(null);
    try {
      await createAtfSuite({ name: name.trim(), tableId, assertMinRecords: minRecords });
      setName("");
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create suite");
    } finally {
      setBusy(false);
    }
  }

  async function handleRun(id: string) {
    setBusy(true);
    setError(null);
    try {
      await runAtfSuite(id);
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to run suite");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Automated Test Framework (ATF)</h1>
        <p className="text-secondary small mb-0">Create and execute no-code record/API verification suites inside NEXORA.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Test Suites</h2>
          <div className="list-group">
            {suites.map((s) => (
              <div key={s.id} className="list-group-item small d-flex justify-content-between align-items-center">
                <div>
                  <strong>{s.name}</strong> · <span className={`badge ${s.lastStatus === "PASSED" ? "text-bg-success" : s.lastStatus === "FAILED" ? "text-bg-danger" : "text-bg-light"}`}>{s.lastStatus}</span>
                  {s.lastMessage ? <div className="text-secondary">{s.lastMessage}</div> : null}
                </div>
                <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy} onClick={() => void handleRun(s.id)}>
                  Run
                </button>
              </div>
            ))}
            {suites.length === 0 ? <div className="text-secondary small">No ATF suites yet.</div> : null}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">New ATF Suite</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Suite name" value={name} onChange={(e) => setName(e.target.value)} />
          <select className="form-select form-select-sm mb-2" value={tableId} onChange={(e) => setTableId(e.target.value)}>
            {tables.map((t) => <option key={t.id} value={t.id}>{t.label}</option>)}
          </select>
          <div className="mb-2">
            <label className="form-label" htmlFor="atf-min">Assert minimum records</label>
            <input id="atf-min" type="number" min={0} className="form-control form-control-sm" value={minRecords} onChange={(e) => setMinRecords(Number(e.target.value))} />
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !name.trim() || !tableId} onClick={() => void handleCreate()}>
            Save Suite
          </button>
        </section>
      </div>
    </AppShell>
  );
}
