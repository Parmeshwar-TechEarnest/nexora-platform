import { useEffect, useState } from "react";
import { fetchRecords, fetchTables, saveRecord } from "../api";
import type { DataRecord, TableSummary } from "../api";
import { AppShell } from "../components/AppShell";

export function ItamPage() {
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [tableId, setTableId] = useState("");
  const [records, setRecords] = useState<DataRecord[]>([]);
  const [assetName, setAssetName] = useState("");
  const [serial, setSerial] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    fetchTables()
      .then((list) => {
        const itam = list.filter((t) => /asset|hardware|software|license|itam/i.test(t.label));
        const choices = itam.length > 0 ? itam : list;
        setTables(choices);
        if (choices.length > 0) setTableId(choices[0].id);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load ITAM tables"));
  }, []);

  useEffect(() => {
    if (!tableId) return;
    fetchRecords(tableId)
      .then(setRecords)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load assets"));
  }, [tableId]);

  async function handleCreate() {
    if (!tableId || !assetName.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await saveRecord(tableId, { name: assetName.trim(), short_description: assetName.trim(), serial_number: serial.trim() });
      setAssetName("");
      setSerial("");
      setRecords(await fetchRecords(tableId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create asset");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">IT Asset Management (ITAM)</h1>
        <p className="text-secondary small mb-0">Track hardware assets, software licenses, and lifecycle assignments.</p>
      </div>
      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Asset Register</h2>
          <select className="form-select form-select-sm mb-3" value={tableId} onChange={(e) => setTableId(e.target.value)}>
            {tables.map((t) => <option key={t.id} value={t.id}>{t.label}</option>)}
          </select>
          <div className="list-group">
            {records.slice(0, 20).map((r) => (
              <div key={r.id} className="list-group-item small">
                <strong>{r.values.name || r.values.short_description || r.values.number || r.id.slice(0, 8)}</strong>
                {r.values.serial_number ? ` · SN: ${r.values.serial_number}` : ""}
              </div>
            ))}
            {records.length === 0 ? <div className="text-secondary small">No assets recorded yet.</div> : null}
          </div>
        </section>
        <section className="panel">
          <h2 className="h5">Register Asset</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Asset name / model" value={assetName} onChange={(e) => setAssetName(e.target.value)} />
          <input className="form-control form-control-sm mb-2" placeholder="Serial number (optional)" value={serial} onChange={(e) => setSerial(e.target.value)} />
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !tableId || !assetName.trim()} onClick={() => void handleCreate()}>
            Add Asset
          </button>
        </section>
      </div>
    </AppShell>
  );
}
