import { useEffect, useState } from "react";
import {
  createCmdbRelationship,
  fetchCmdbRelationships,
  fetchRecords,
  fetchTables,
} from "../api";
import type { CmdbRelationshipRecord, DataRecord, TableSummary } from "../api";
import { AppShell } from "../components/AppShell";

export function CmdbPage() {
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [selectedTableId, setSelectedTableId] = useState("");
  const [records, setRecords] = useState<DataRecord[]>([]);
  const [relationships, setRelationships] = useState<CmdbRelationshipRecord[]>([]);

  const [fromRecordId, setFromRecordId] = useState("");
  const [relType, setRelType] = useState("DEPENDS_ON");
  const [toRecordId, setToRecordId] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [loadedTables, loadedRels] = await Promise.all([fetchTables(), fetchCmdbRelationships()]);
    setTables(loadedTables);
    setRelationships(loadedRels);
    if (!selectedTableId && loadedTables.length > 0) {
      setSelectedTableId(loadedTables[0].id);
    }
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load CMDB"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!selectedTableId) {
      return;
    }
    fetchRecords(selectedTableId)
      .then((rows) => {
        setRecords(rows);
        if (rows.length > 0) {
          setFromRecordId(rows[0].id);
          setToRecordId(rows[Math.min(1, rows.length - 1)].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load CI records"));
  }, [selectedTableId]);

  function recordLabel(row: DataRecord): string {
    return row.values.name || row.values.short_description || row.values.number || row.id.slice(0, 8);
  }

  async function handleCreateRel() {
    if (!selectedTableId || !fromRecordId || !toRecordId) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const fromRow = records.find((r) => r.id === fromRecordId);
      const toRow = records.find((r) => r.id === toRecordId);
      await createCmdbRelationship({
        fromTableId: selectedTableId,
        fromRecordId,
        fromLabel: fromRow ? recordLabel(fromRow) : fromRecordId,
        relationshipType: relType,
        toTableId: selectedTableId,
        toRecordId,
        toLabel: toRow ? recordLabel(toRow) : toRecordId,
      });
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create relationship");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">CMDB & Dependency Map</h1>
        <p className="text-secondary small mb-0">Browse configuration item classes, CIs, and upstream/downstream service relationships.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">CI Classes & Items</h2>
          <div className="mb-3">
            <label className="form-label" htmlFor="cmdb-table">CI Class / Table</label>
            <select
              id="cmdb-table"
              className="form-select form-select-sm"
              value={selectedTableId}
              onChange={(e) => setSelectedTableId(e.target.value)}
            >
              {tables.map((t) => (
                <option key={t.id} value={t.id}>{t.label}</option>
              ))}
            </select>
          </div>
          <div className="list-group">
            {records.slice(0, 20).map((row) => (
              <div key={row.id} className="list-group-item small">
                <strong>{recordLabel(row)}</strong>
                <div className="text-secondary">{row.id}</div>
              </div>
            ))}
            {records.length === 0 ? <div className="text-secondary small">No CIs in this class yet.</div> : null}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">Dependency Map ({relationships.length})</h2>
          <div className="list-group mb-3">
            {relationships.map((rel) => (
              <div key={rel.id} className="list-group-item small">
                <strong>{rel.fromLabel || rel.fromRecordId.slice(0, 8)}</strong>{" "}
                <span className="badge text-bg-light">{rel.relationshipType}</span>{" "}
                <strong>{rel.toLabel || rel.toRecordId.slice(0, 8)}</strong>
              </div>
            ))}
            {relationships.length === 0 ? <div className="text-secondary small">No CI relationships yet.</div> : null}
          </div>

          <h3 className="h6">Add Relationship</h3>
          <div className="row g-2 mb-2">
            <div className="col-md-4">
              <select className="form-select form-select-sm" value={fromRecordId} onChange={(e) => setFromRecordId(e.target.value)}>
                {records.map((r) => (
                  <option key={r.id} value={r.id}>{recordLabel(r)}</option>
                ))}
              </select>
            </div>
            <div className="col-md-4">
              <select className="form-select form-select-sm" value={relType} onChange={(e) => setRelType(e.target.value)}>
                <option value="DEPENDS_ON">DEPENDS_ON</option>
                <option value="RUNS_ON">RUNS_ON</option>
                <option value="HOSTED_BY">HOSTED_BY</option>
                <option value="CONNECTS_TO">CONNECTS_TO</option>
              </select>
            </div>
            <div className="col-md-4">
              <select className="form-select form-select-sm" value={toRecordId} onChange={(e) => setToRecordId(e.target.value)}>
                {records.map((r) => (
                  <option key={r.id} value={r.id}>{recordLabel(r)}</option>
                ))}
              </select>
            </div>
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !fromRecordId || !toRecordId} onClick={() => void handleCreateRel()}>
            Add relationship
          </button>
        </section>
      </div>
    </AppShell>
  );
}
