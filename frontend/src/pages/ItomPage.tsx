import { useEffect, useState } from "react";
import { fetchRecords, fetchTables, saveRecord } from "../api";
import type { DataRecord, TableSummary } from "../api";
import { AppShell } from "../components/AppShell";

export function ItomPage() {
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [tableId, setTableId] = useState("");
  const [records, setRecords] = useState<DataRecord[]>([]);
  const [alertTitle, setAlertTitle] = useState("");
  const [severity, setSeverity] = useState("WARNING");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    fetchTables()
      .then((list) => {
        const itom = list.filter((t) => /event|alert|service|discovery|itom|ci/i.test(t.label));
        const choices = itom.length > 0 ? itom : list;
        setTables(choices);
        if (choices.length > 0) setTableId(choices[0].id);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load ITOM tables"));
  }, []);

  useEffect(() => {
    if (!tableId) return;
    fetchRecords(tableId)
      .then(setRecords)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load ITOM records"));
  }, [tableId]);

  async function handleCreate() {
    if (!tableId || !alertTitle.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await saveRecord(tableId, { short_description: alertTitle.trim(), severity });
      setAlertTitle("");
      setRecords(await fetchRecords(tableId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to log event/alert");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">IT Operations Management (ITOM)</h1>
        <p className="text-secondary small mb-0">Monitor operational events, alerts, and service health.</p>
      </div>
      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Events &amp; Alerts</h2>
          <select className="form-select form-select-sm mb-3" value={tableId} onChange={(e) => setTableId(e.target.value)}>
            {tables.map((t) => <option key={t.id} value={t.id}>{t.label}</option>)}
          </select>
          <div className="list-group">
            {records.slice(0, 20).map((r) => (
              <div key={r.id} className="list-group-item small">
                <strong>{r.values.short_description || r.values.name || r.values.number || r.id.slice(0, 8)}</strong>
                {r.values.severity ? ` · ${r.values.severity}` : ""}
              </div>
            ))}
            {records.length === 0 ? <div className="text-secondary small">No operational events yet.</div> : null}
          </div>
        </section>
        <section className="panel">
          <h2 className="h5">Log Event / Alert</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Alert summary" value={alertTitle} onChange={(e) => setAlertTitle(e.target.value)} />
          <select className="form-select form-select-sm mb-2" value={severity} onChange={(e) => setSeverity(e.target.value)}>
            <option value="INFO">INFO</option>
            <option value="WARNING">WARNING</option>
            <option value="CRITICAL">CRITICAL</option>
          </select>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !tableId || !alertTitle.trim()} onClick={() => void handleCreate()}>
            Create Alert
          </button>
        </section>
      </div>
    </AppShell>
  );
}
