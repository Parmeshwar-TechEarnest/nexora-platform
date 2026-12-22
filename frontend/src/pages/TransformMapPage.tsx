import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import { createTransformMap, fetchTables, fetchTransformMaps } from "../api";
import type { TableSummary, TransformMapRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function TransformMapPage() {
  const { user } = useAuth();
  const [maps, setMaps] = useState<TransformMapRecord[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [name, setName] = useState("");
  const [targetTableId, setTargetTableId] = useState("");
  const [coalesceField, setCoalesceField] = useState("number");
  const [fieldMappingsJson, setFieldMappingsJson] = useState('{"summary":"short_description"}');
  const [onBeforeScript, setOnBeforeScript] = useState("");
  const [scheduleCron, setScheduleCron] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [loadedMaps, loadedTables] = await Promise.all([fetchTransformMaps(), fetchTables()]);
    setMaps(loadedMaps);
    setTables(loadedTables);
    if (!targetTableId && loadedTables.length > 0) {
      setTargetTableId(loadedTables[0].id);
    }
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") return;
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load transform maps"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleCreate() {
    if (!name.trim() || !targetTableId) return;
    setBusy(true);
    setError(null);
    try {
      await createTransformMap({
        name: name.trim(),
        targetTableId,
        coalesceField: coalesceField.trim(),
        fieldMappingsJson: fieldMappingsJson.trim(),
        onBeforeScript,
        scheduleCron: scheduleCron.trim(),
      });
      setName("");
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create transform map");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Import Transform Maps (IMP-1…4)</h1>
        <p className="text-secondary small mb-0">Configure field mappings, coalesce upsert keys, onBefore transform scripts, and scheduled imports.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Transform Maps</h2>
          <div className="list-group">
            {maps.map((m) => (
              <div key={m.id} className="list-group-item small">
                <strong>{m.name}</strong>
                {m.coalesceField ? ` · coalesce: ${m.coalesceField}` : ""}
                {m.scheduleCron ? ` · cron: ${m.scheduleCron}` : ""}
                <div className="font-monospace text-secondary">{m.fieldMappingsJson}</div>
              </div>
            ))}
            {maps.length === 0 ? <div className="text-secondary small">No transform maps yet.</div> : null}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">New Transform Map</h2>
          <div className="mb-2">
            <label className="form-label" htmlFor="tm-name">Name</label>
            <input id="tm-name" className="form-control form-control-sm" value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Incident CSV Import" />
          </div>
          <div className="mb-2">
            <label className="form-label" htmlFor="tm-table">Target table</label>
            <select id="tm-table" className="form-select form-select-sm" value={targetTableId} onChange={(e) => setTargetTableId(e.target.value)}>
              {tables.map((t) => (
                <option key={t.id} value={t.id}>{t.label}</option>
              ))}
            </select>
          </div>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <label className="form-label" htmlFor="tm-coalesce">Coalesce field</label>
              <input id="tm-coalesce" className="form-control form-control-sm" value={coalesceField} onChange={(e) => setCoalesceField(e.target.value)} />
            </div>
            <div className="col-md-6">
              <label className="form-label" htmlFor="tm-cron">Schedule cron (optional)</label>
              <input id="tm-cron" className="form-control form-control-sm" value={scheduleCron} onChange={(e) => setScheduleCron(e.target.value)} placeholder="0 0 * * *" />
            </div>
          </div>
          <div className="mb-2">
            <label className="form-label" htmlFor="tm-map">Field mappings (JSON)</label>
            <textarea id="tm-map" className="form-control font-monospace small" rows={2} value={fieldMappingsJson} onChange={(e) => setFieldMappingsJson(e.target.value)} />
          </div>
          <div className="mb-2">
            <label className="form-label" htmlFor="tm-script">onBefore script (optional)</label>
            <textarea id="tm-script" className="form-control font-monospace small" rows={3} value={onBeforeScript} onChange={(e) => setOnBeforeScript(e.target.value)} />
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !name.trim() || !targetTableId} onClick={() => void handleCreate()}>
            Save transform map
          </button>
        </section>
      </div>
    </AppShell>
  );
}
