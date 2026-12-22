import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  fetchDictionaryOverrides,
  fetchFieldDependencies,
  fetchSchemaMap,
  saveDictionaryOverride,
  saveFieldDependency,
} from "../api";
import type {
  DictionaryOverrideRecord,
  FieldDependencyRecord,
  SchemaMapData,
} from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function SchemaPage() {
  const { user } = useAuth();
  const [schemaMap, setSchemaMap] = useState<SchemaMapData | null>(null);
  const [selectedTableId, setSelectedTableId] = useState("");
  const [overrides, setOverrides] = useState<DictionaryOverrideRecord[]>([]);
  const [dependencies, setDependencies] = useState<FieldDependencyRecord[]>([]);

  const [ovField, setOvField] = useState("");
  const [ovLabel, setOvLabel] = useState("");
  const [ovDefault, setOvDefault] = useState("");
  const [ovMandatory, setOvMandatory] = useState(false);
  const [ovReadOnly, setOvReadOnly] = useState(false);

  const [depController, setDepController] = useState("");
  const [depValue, setDepValue] = useState("");
  const [depDependent, setDepDependent] = useState("");
  const [depAllowed, setDepAllowed] = useState("");

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchSchemaMap()
      .then((data) => {
        setSchemaMap(data);
        if (data.nodes.length > 0) {
          setSelectedTableId(data.nodes[0].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load schema map"));
  }, [user]);

  async function loadTableDetails(tableId: string) {
    if (!tableId) {
      return;
    }
    const [loadedOv, loadedDep] = await Promise.all([
      fetchDictionaryOverrides(tableId),
      fetchFieldDependencies(tableId),
    ]);
    setOverrides(loadedOv);
    setDependencies(loadedDep);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN" || !selectedTableId) {
      return;
    }
    loadTableDetails(selectedTableId).catch((caught: unknown) =>
      setError(caught instanceof Error ? caught.message : "Unable to load table schema details"),
    );
  }, [user, selectedTableId]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleSaveOverride() {
    if (!selectedTableId || !ovField.trim()) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await saveDictionaryOverride({
        tableId: selectedTableId,
        fieldName: ovField.trim(),
        overrideLabel: ovLabel.trim(),
        defaultValue: ovDefault.trim(),
        mandatory: ovMandatory,
        readOnly: ovReadOnly,
      });
      setOvField("");
      setOvLabel("");
      setOvDefault("");
      setOvMandatory(false);
      setOvReadOnly(false);
      await loadTableDetails(selectedTableId);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save dictionary override");
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveDependency() {
    if (!selectedTableId || !depController.trim() || !depValue.trim() || !depDependent.trim()) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await saveFieldDependency({
        tableId: selectedTableId,
        controllerField: depController.trim(),
        controllerValue: depValue.trim(),
        dependentField: depDependent.trim(),
        allowedValues: depAllowed.trim(),
      });
      setDepController("");
      setDepValue("");
      setDepDependent("");
      setDepAllowed("");
      await loadTableDetails(selectedTableId);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save field dependency");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Schema UX</h1>
        <p className="text-secondary small mb-0">Visual schema map, dictionary overrides, and field dependencies.</p>
      </div>

      <section className="panel mb-3">
        <h2 className="h5">1. Visual Schema Map</h2>
        {schemaMap ? (
          <div className="row g-3">
            <div className="col-md-6">
              <h3 className="h6">Tables ({schemaMap.nodes.length})</h3>
              <div className="list-group">
                {schemaMap.nodes.map((node) => (
                  <button
                    key={node.id}
                    type="button"
                    className={`list-group-item list-group-item-action d-flex justify-content-between align-items-center ${node.id === selectedTableId ? "active" : ""}`}
                    onClick={() => setSelectedTableId(node.id)}
                  >
                    <span>
                      {node.label} {node.extendsTask ? <small className="opacity-75">(extends Task)</small> : null}
                    </span>
                    <span className="badge text-bg-light">{node.fieldCount} fields</span>
                  </button>
                ))}
              </div>
            </div>
            <div className="col-md-6">
              <h3 className="h6">Relationships & References ({schemaMap.edges.length})</h3>
              <div className="list-group">
                {schemaMap.edges.map((edge, idx) => (
                  <div key={`${edge.fromTableId}-${edge.fieldName}-${idx}`} className="list-group-item small">
                    <strong>{edge.fromLabel}</strong> · <code>{edge.fieldName}</code> → <strong>{edge.targetLabel}</strong>{" "}
                    <span className="badge text-bg-light">{edge.kind}</span>
                  </div>
                ))}
                {schemaMap.edges.length === 0 ? <div className="text-secondary small">No relationships yet.</div> : null}
              </div>
            </div>
          </div>
        ) : (
          <p className="text-secondary small mb-0">Loading schema map...</p>
        )}
      </section>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">2. Dictionary Overrides</h2>
          <div className="list-group mb-3">
            {overrides.map((ov) => (
              <div key={ov.id} className="list-group-item small">
                <strong>{ov.fieldName}</strong>
                {ov.overrideLabel ? ` → "${ov.overrideLabel}"` : ""}
                {ov.defaultValue ? ` · default: ${ov.defaultValue}` : ""}
                {ov.mandatory ? " · Mandatory" : ""}
                {ov.readOnly ? " · Read-only" : ""}
              </div>
            ))}
            {overrides.length === 0 ? <div className="text-secondary small">No overrides for this table.</div> : null}
          </div>

          <div className="row g-2 mb-2">
            <div className="col-md-4">
              <input className="form-control form-control-sm" placeholder="Field name" value={ovField} onChange={(e) => setOvField(e.target.value)} />
            </div>
            <div className="col-md-4">
              <input className="form-control form-control-sm" placeholder="Override label" value={ovLabel} onChange={(e) => setOvLabel(e.target.value)} />
            </div>
            <div className="col-md-4">
              <input className="form-control form-control-sm" placeholder="Default value" value={ovDefault} onChange={(e) => setOvDefault(e.target.value)} />
            </div>
          </div>
          <div className="d-flex gap-3 mb-2">
            <label className="form-check-label small">
              <input type="checkbox" className="form-check-input me-1" checked={ovMandatory} onChange={(e) => setOvMandatory(e.target.checked)} />
              Mandatory
            </label>
            <label className="form-check-label small">
              <input type="checkbox" className="form-check-input me-1" checked={ovReadOnly} onChange={(e) => setOvReadOnly(e.target.checked)} />
              Read-only
            </label>
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !selectedTableId || !ovField.trim()} onClick={() => void handleSaveOverride()}>
            Save override
          </button>
        </section>

        <section className="panel">
          <h2 className="h5">3. Field Dependencies</h2>
          <div className="list-group mb-3">
            {dependencies.map((dep) => (
              <div key={dep.id} className="list-group-item small">
                When <code>{dep.controllerField}</code> = <strong>{dep.controllerValue}</strong> → <code>{dep.dependentField}</code>
                {dep.allowedValues ? ` (${dep.allowedValues})` : ""}
              </div>
            ))}
            {dependencies.length === 0 ? <div className="text-secondary small">No dependencies for this table.</div> : null}
          </div>

          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Controller field" value={depController} onChange={(e) => setDepController(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Controller value" value={depValue} onChange={(e) => setDepValue(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Dependent field" value={depDependent} onChange={(e) => setDepDependent(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Allowed values (comma-separated)" value={depAllowed} onChange={(e) => setDepAllowed(e.target.value)} />
            </div>
          </div>
          <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy || !selectedTableId || !depController.trim() || !depValue.trim() || !depDependent.trim()} onClick={() => void handleSaveDependency()}>
            Save dependency
          </button>
        </section>
      </div>
    </AppShell>
  );
}
