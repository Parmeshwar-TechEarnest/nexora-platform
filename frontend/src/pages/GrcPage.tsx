import { useEffect, useState } from "react";
import { fetchRecords, fetchTables, saveRecord } from "../api";
import type { DataRecord, TableSummary } from "../api";
import { AppShell } from "../components/AppShell";

export function GrcPage() {
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [tableId, setTableId] = useState("");
  const [records, setRecords] = useState<DataRecord[]>([]);
  const [title, setTitle] = useState("");
  const [riskLevel, setRiskLevel] = useState("MEDIUM");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    fetchTables()
      .then((list) => {
        const grc = list.filter((t) => /risk|policy|control|audit|compliance|grc/i.test(t.label));
        const choices = grc.length > 0 ? grc : list;
        setTables(choices);
        if (choices.length > 0) setTableId(choices[0].id);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load GRC tables"));
  }, []);

  useEffect(() => {
    if (!tableId) return;
    fetchRecords(tableId)
      .then(setRecords)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load GRC records"));
  }, [tableId]);

  async function handleCreate() {
    if (!tableId || !title.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await saveRecord(tableId, { short_description: title.trim(), name: title.trim(), risk: riskLevel });
      setTitle("");
      setRecords(await fetchRecords(tableId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create GRC item");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Governance, Risk &amp; Compliance (GRC)</h1>
        <p className="text-secondary small mb-0">Manage policies, controls, risk assessments, and compliance audits.</p>
      </div>
      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Controls &amp; Risks</h2>
          <select className="form-select form-select-sm mb-3" value={tableId} onChange={(e) => setTableId(e.target.value)}>
            {tables.map((t) => <option key={t.id} value={t.id}>{t.label}</option>)}
          </select>
          <div className="list-group">
            {records.slice(0, 20).map((r) => (
              <div key={r.id} className="list-group-item small">
                <strong>{r.values.short_description || r.values.name || r.values.number || r.id.slice(0, 8)}</strong>
                {r.values.risk ? ` · Risk: ${r.values.risk}` : ""}
              </div>
            ))}
            {records.length === 0 ? <div className="text-secondary small">No GRC records yet.</div> : null}
          </div>
        </section>
        <section className="panel">
          <h2 className="h5">New Risk / Control</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Control or risk title" value={title} onChange={(e) => setTitle(e.target.value)} />
          <select className="form-select form-select-sm mb-2" value={riskLevel} onChange={(e) => setRiskLevel(e.target.value)}>
            <option value="LOW">LOW</option>
            <option value="MEDIUM">MEDIUM</option>
            <option value="HIGH">HIGH</option>
          </select>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !tableId || !title.trim()} onClick={() => void handleCreate()}>
            Save Item
          </button>
        </section>
      </div>
    </AppShell>
  );
}
