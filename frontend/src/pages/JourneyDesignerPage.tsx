import { useEffect, useMemo, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import { exportJourney, fetchJourneyRunOverlay, fetchJourneyRuns, fetchJourneys, saveJourneySteps } from "../api";
import type { JourneyGraph, JourneyRunOverlay, JourneyRunSummary, JourneyStep, JourneyStepWrite } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

function toWrite(step: JourneyStep): JourneyStepWrite {
  return {
    action: step.action,
    approverField: step.approverField || "",
    taskTable: step.taskTable || "",
    shortDescription: step.shortDescription || "",
    assignmentGroup: step.assignmentGroup || "",
    notification: step.notification || "",
    recipientField: step.recipientField || "",
    matchField: step.matchField || "",
    matchFrom: step.matchFrom || "",
    whenField: step.whenField || "",
    whenValue: step.whenValue || "",
    createIfMissing: step.createIfMissing ?? null,
    updateExisting: step.updateExisting ?? null,
    assignments: step.assignments?.length
      ? step.assignments.map((row) => ({ field: row.field, value: row.value }))
      : [],
  };
}

function draftFromJourney(journey: JourneyGraph | null): JourneyStepWrite[] {
  if (!journey) {
    return [];
  }
  return journey.steps.map(toWrite);
}

function newStep(action: "TASK" | "APPROVAL" | "SET"): JourneyStepWrite {
  if (action === "APPROVAL") {
    return { action: "APPROVAL", approverField: "Manager", assignments: [] };
  }
  if (action === "SET") {
    return {
      action: "SET",
      taskTable: "Employee profile",
      updateExisting: true,
      createIfMissing: false,
      assignments: [{ field: "Status", value: "On leave" }],
    };
  }
  return {
    action: "TASK",
    taskTable: "HR case",
    shortDescription: "New journey task",
    assignmentGroup: "HR General",
    assignments: [],
  };
}

function stepPreview(step: JourneyStepWrite): { label: string; detail: string } {
  const action = (step.action || "").toUpperCase();
  if (action === "APPROVAL") {
    return { label: `Ask ${step.approverField || "approver"}`, detail: "Wait for approval" };
  }
  if (action === "TASK") {
    return {
      label: step.shortDescription || "Create task",
      detail: step.assignmentGroup
        ? `${step.taskTable || "HR case"} → ${step.assignmentGroup}`
        : (step.taskTable || ""),
    };
  }
  if (action === "SET") {
    const first = step.assignments?.[0];
    return {
      label: step.taskTable ? `Update ${step.taskTable}` : "Set fields",
      detail: first ? `${first.field} = ${first.value}` : "",
    };
  }
  if (action === "NOTIFY") {
    return { label: step.notification || "Send notification", detail: step.recipientField || "" };
  }
  return { label: action || "Step", detail: "" };
}

export function JourneyDesignerPage() {
  const { user } = useAuth();
  const [journeys, setJourneys] = useState<JourneyGraph[]>([]);
  const [selectedId, setSelectedId] = useState<string>("");
  const [runs, setRuns] = useState<JourneyRunSummary[]>([]);
  const [selectedRunId, setSelectedRunId] = useState<string>("");
  const [overlay, setOverlay] = useState<JourneyRunOverlay | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState<JourneyStepWrite[]>([]);
  const [saving, setSaving] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [savedNote, setSavedNote] = useState<string | null>(null);

  const staff = Boolean(user && (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT")));
  const canEdit = Boolean(user?.roles.includes("ADMIN"));

  useEffect(() => {
    if (!staff) {
      return;
    }
    setLoading(true);
    fetchJourneys()
      .then((listed) => {
        setJourneys(listed);
        setSelectedId((current) => current || listed[0]?.id || "");
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load journeys"))
      .finally(() => setLoading(false));
  }, [staff]);

  const selected = useMemo(
    () => journeys.find((journey) => journey.id === selectedId) ?? journeys[0] ?? null,
    [journeys, selectedId],
  );

  useEffect(() => {
    if (editing) {
      return;
    }
    if (!selected) {
      setRuns([]);
      setSelectedRunId("");
      setOverlay(null);
      return;
    }
    fetchJourneyRuns(selected.id)
      .then((listed) => {
        setRuns(listed);
        setSelectedRunId((current) => {
          if (current && listed.some((run) => run.id === current)) {
            return current;
          }
          return listed[0]?.id || "";
        });
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load journey runs"));
  }, [selected, editing]);

  useEffect(() => {
    if (editing || !selectedRunId) {
      setOverlay(null);
      return;
    }
    fetchJourneyRunOverlay(selectedRunId)
      .then(setOverlay)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load run overlay"));
  }, [selectedRunId, editing]);

  useEffect(() => {
    if (!editing) {
      setDraft(draftFromJourney(selected));
    }
  }, [selected, editing]);

  if (user && !staff) {
    return <Navigate to="/home" replace />;
  }

  const stepState = (index: number): string => {
    if (!overlay || editing) {
      return "";
    }
    return overlay.steps.find((step) => step.index === index)?.state ?? "PENDING";
  };

  const canvasSteps = editing
    ? draft.map((step, index) => ({ index, action: step.action, ...stepPreview(step) }))
    : (selected?.steps ?? []);

  function beginEdit() {
    if (!selected || !canEdit) {
      return;
    }
    setError(null);
    setSavedNote(null);
    setDraft(draftFromJourney(selected));
    setEditing(true);
    setOverlay(null);
  }

  function cancelEdit() {
    setEditing(false);
    setDraft(draftFromJourney(selected));
    setError(null);
  }

  async function saveEdit() {
    if (!selected) {
      return;
    }
    setSaving(true);
    setError(null);
    setSavedNote(null);
    try {
      const updated = await saveJourneySteps(selected.id, draft);
      setJourneys((current) => current.map((journey) => (journey.id === updated.id ? updated : journey)));
      setEditing(false);
      setSavedNote(`Saved ${updated.steps.length} steps on ${updated.name}`);
    } catch (caught: unknown) {
      setError(caught instanceof Error ? caught.message : "Unable to save journey steps");
    } finally {
      setSaving(false);
    }
  }

  async function exportSelected() {
    if (!selected || !canEdit) {
      return;
    }
    setExporting(true);
    setError(null);
    setSavedNote(null);
    try {
      const result = await exportJourney(selected.id);
      const flowTargets = result.changes.filter((change) => change.kind === "FLOW").map((change) => change.target);
      setSavedNote(
        `Exported ${result.journeyName} (${result.stepCount} steps) to update set “${result.updateSetName}”`
        + (flowTargets.length ? ` · FLOW ${flowTargets.join(", ")}` : ""),
      );
    } catch (caught: unknown) {
      setError(caught instanceof Error ? caught.message : "Unable to export journey");
    } finally {
      setExporting(false);
    }
  }

  function moveStep(index: number, delta: number) {
    setDraft((current) => {
      const next = [...current];
      const target = index + delta;
      if (target < 0 || target >= next.length) {
        return current;
      }
      const [row] = next.splice(index, 1);
      next.splice(target, 0, row);
      return next;
    });
  }

  function removeStep(index: number) {
    setDraft((current) => current.filter((_, row) => row !== index));
  }

  function updateStep(index: number, patch: Partial<JourneyStepWrite>) {
    setDraft((current) => current.map((step, row) => (row === index ? { ...step, ...patch } : step)));
  }

  function updateAssignment(index: number, field: string, value: string) {
    setDraft((current) => current.map((step, row) => {
      if (row !== index) {
        return step;
      }
      const assignments = [...(step.assignments?.length ? step.assignments : [{ field: "", value: "" }])];
      assignments[0] = { field, value };
      return { ...step, assignments };
    }));
  }

  return (
    <AppShell workspace={user?.role === "ADMIN" ? "admin" : "work"}>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Designer</p>
          <h1 className="h2 mb-1">Journey designer</h1>
          <p className="text-secondary mb-0">
            View lifecycle journeys, overlay a live run, edit steps, or export a journey into an update set for promotion.
          </p>
        </div>
        <div className="d-flex flex-wrap gap-2">
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/portal">Portal designer</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/apps/hrsd">HR app</Link>
          {user?.role === "ADMIN" ? <Link className="btn btn-outline-secondary btn-sm" to="/admin">Admin</Link> : null}
        </div>
      </div>

      {error ? <div className="alert alert-danger mx-3">{error}</div> : null}
      {savedNote ? <div className="alert alert-success mx-3">{savedNote}</div> : null}

      {loading ? <p className="page-status">Loading journeys…</p> : null}

      {!loading && journeys.length === 0 && !error ? (
        <section className="empty-panel">
          <h2 className="h5">No lifecycle journeys yet</h2>
          <p className="mb-0 text-secondary">
            Install or upgrade HR Service Delivery so Hire, Transfer, Leave, and Offboarding flows are present.
          </p>
        </section>
      ) : null}

      {!loading && journeys.length > 0 ? (
        <div className="designer-shell">
          <div className="designer-toolbar">
            <div className="designer-toolbar-meta">
              <strong>{selected?.name ?? "Journey"}</strong>
              <span className="status-pill">{editing ? "Editing" : "Live"}</span>
              {overlay ? <span className={`status-pill journey-run-${overlay.status.toLowerCase()}`}>{overlay.status}</span> : null}
              {selected?.applicationCode ? <span className="status-pill">{selected.applicationCode}</span> : null}
            </div>
            <div className="designer-toolbar-actions">
              {!editing ? (
                <>
                  <label className="form-label mb-0 me-2" htmlFor="journey-run-pick">Live run</label>
                  <select
                    id="journey-run-pick"
                    className="form-select form-select-sm"
                    style={{ width: "auto", minWidth: "220px" }}
                    value={selectedRunId}
                    onChange={(event) => setSelectedRunId(event.target.value)}
                    disabled={runs.length === 0}
                  >
                    {runs.length === 0 ? <option value="">No runs yet</option> : null}
                    {runs.map((run) => (
                      <option key={run.id} value={run.id}>
                        {run.recordLabel} · {run.status}
                      </option>
                    ))}
                  </select>
                  {canEdit ? (
                    <>
                      <button type="button" className="btn btn-sm btn-outline-secondary ms-2" onClick={exportSelected} disabled={exporting}>
                        {exporting ? "Exporting…" : "Export to update set"}
                      </button>
                      <button type="button" className="btn btn-sm btn-primary ms-2" onClick={beginEdit}>
                        Edit steps
                      </button>
                    </>
                  ) : null}
                </>
              ) : (
                <>
                  <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setDraft((rows) => [...rows, newStep("TASK")])}>
                    Add task
                  </button>
                  <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setDraft((rows) => [...rows, newStep("APPROVAL")])}>
                    Add approval
                  </button>
                  <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => setDraft((rows) => [...rows, newStep("SET")])}>
                    Add set
                  </button>
                  <button type="button" className="btn btn-sm btn-outline-secondary" onClick={cancelEdit} disabled={saving}>
                    Cancel
                  </button>
                  <button type="button" className="btn btn-sm btn-primary" onClick={saveEdit} disabled={saving || draft.length === 0}>
                    {saving ? "Saving…" : "Save steps"}
                  </button>
                </>
              )}
            </div>
          </div>

          <div className="designer-layout">
            <aside className="designer-panel" aria-label="Journeys">
              <div className="designer-panel-head">
                <h2>Journeys</h2>
                <span className="text-secondary">{journeys.length}</span>
              </div>
              <div className="designer-panel-body designer-pick">
                <label className="form-label" htmlFor="journey-pick">Select journey</label>
                <select
                  id="journey-pick"
                  className="form-select form-select-sm"
                  value={selected?.id ?? ""}
                  disabled={editing}
                  onChange={(event) => setSelectedId(event.target.value)}
                >
                  {journeys.map((journey) => (
                    <option key={journey.id} value={journey.id}>{journey.name}</option>
                  ))}
                </select>
              </div>
              <ul className="designer-list designer-sidebar-list">
                {journeys.map((journey) => (
                  <li key={journey.id}>
                    <button
                      type="button"
                      className={`designer-list-item ${selected?.id === journey.id ? "is-active" : ""}`}
                      onClick={() => {
                        if (!editing) {
                          setSelectedId(journey.id);
                        }
                      }}
                      disabled={editing}
                      aria-current={selected?.id === journey.id ? "true" : undefined}
                    >
                      <span>
                        <span className="designer-list-title">{journey.name}</span>
                        <span className="designer-list-meta">
                          {journey.conditionField && journey.conditionValue
                            ? `${journey.conditionField} = ${journey.conditionValue}`
                            : journey.table}
                          {" · "}
                          {journey.steps.length} steps
                        </span>
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            </aside>

            <section className="designer-panel journey-canvas-panel" aria-live="polite">
              {selected ? (
                <>
                  <div className="designer-panel-head">
                    <div>
                      <h2>{selected.name}</h2>
                      <p className="text-secondary mb-0 mt-1">
                        {editing
                          ? "Reorder or add steps, then save to the behavior definition."
                          : overlay
                            ? `${overlay.recordLabel} · ${overlay.status}`
                            : selected.detail || "Lifecycle flow"}
                        {!editing && !overlay && selected.when ? ` · ${selected.when}` : ""}
                      </p>
                    </div>
                  </div>
                  <div className="designer-panel-body">
                    <ul className="designer-legend mb-3" aria-label="Step types">
                      <li><span className="designer-swatch designer-swatch-start" aria-hidden="true" />Start / End</li>
                      <li><span className="designer-swatch designer-swatch-approval" aria-hidden="true" />Approval</li>
                      <li><span className="designer-swatch designer-swatch-task" aria-hidden="true" />Task</li>
                      <li><span className="designer-swatch designer-swatch-set" aria-hidden="true" />Set</li>
                      <li><span className="designer-swatch designer-swatch-notify" aria-hidden="true" />Notify</li>
                      {overlay && !editing ? (
                        <>
                          <li><span className="designer-swatch designer-swatch-done" aria-hidden="true" />Done</li>
                          <li><span className="designer-swatch designer-swatch-waiting" aria-hidden="true" />Waiting</li>
                        </>
                      ) : null}
                    </ul>
                    <div className="journey-canvas-scroll">
                      <div className="journey-canvas" role="img" aria-label={`${selected.name} journey graph`}>
                        <div className="journey-node journey-node-start">
                          <span className="journey-node-action">Start</span>
                          <strong>{selected.conditionValue || selected.name}</strong>
                          <span className="journey-node-detail">{selected.table || "Lifecycle event"}</span>
                        </div>
                        {canvasSteps.map((step, index) => {
                          const state = stepState(step.index);
                          const draftStep = editing ? draft[index] : null;
                          return (
                            <div key={`${selected.id}-${index}-${step.action}`} className="journey-rail">
                              <div className="journey-connector" aria-hidden="true" />
                              <div
                                className={[
                                  "journey-node",
                                  `journey-node-${(step.action || "step").toLowerCase()}`,
                                  state ? `journey-state-${state.toLowerCase()}` : "",
                                  editing ? "journey-node-editing" : "",
                                ].filter(Boolean).join(" ")}
                              >
                                <span className="journey-node-index">{index + 1}</span>
                                <span className="journey-node-action">
                                  {step.action}
                                  {state ? ` · ${state}` : ""}
                                </span>
                                <strong>{step.label}</strong>
                                {step.detail ? <span className="journey-node-detail">{step.detail}</span> : null}
                                {editing && draftStep ? (
                                  <div className="journey-edit-fields">
                                    {draftStep.action === "APPROVAL" ? (
                                      <label>
                                        Approver field
                                        <input
                                          className="form-control form-control-sm"
                                          value={draftStep.approverField || ""}
                                          onChange={(event) => updateStep(index, { approverField: event.target.value })}
                                        />
                                      </label>
                                    ) : null}
                                    {draftStep.action === "TASK" ? (
                                      <>
                                        <label>
                                          Description
                                          <input
                                            className="form-control form-control-sm"
                                            value={draftStep.shortDescription || ""}
                                            onChange={(event) => updateStep(index, { shortDescription: event.target.value })}
                                          />
                                        </label>
                                        <label>
                                          Group
                                          <input
                                            className="form-control form-control-sm"
                                            value={draftStep.assignmentGroup || ""}
                                            onChange={(event) => updateStep(index, { assignmentGroup: event.target.value })}
                                          />
                                        </label>
                                      </>
                                    ) : null}
                                    {draftStep.action === "SET" ? (
                                      <>
                                        <label>
                                          Table
                                          <input
                                            className="form-control form-control-sm"
                                            value={draftStep.taskTable || ""}
                                            onChange={(event) => updateStep(index, { taskTable: event.target.value })}
                                          />
                                        </label>
                                        <label>
                                          Field
                                          <input
                                            className="form-control form-control-sm"
                                            value={draftStep.assignments?.[0]?.field || ""}
                                            onChange={(event) => updateAssignment(index, event.target.value, draftStep.assignments?.[0]?.value || "")}
                                          />
                                        </label>
                                        <label>
                                          Value
                                          <input
                                            className="form-control form-control-sm"
                                            value={draftStep.assignments?.[0]?.value || ""}
                                            onChange={(event) => updateAssignment(index, draftStep.assignments?.[0]?.field || "", event.target.value)}
                                          />
                                        </label>
                                      </>
                                    ) : null}
                                    <div className="journey-edit-actions">
                                      <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => moveStep(index, -1)} disabled={index === 0}>
                                        Up
                                      </button>
                                      <button type="button" className="btn btn-sm btn-outline-secondary" onClick={() => moveStep(index, 1)} disabled={index === draft.length - 1}>
                                        Down
                                      </button>
                                      <button type="button" className="btn btn-sm btn-outline-danger" onClick={() => removeStep(index)}>
                                        Remove
                                      </button>
                                    </div>
                                  </div>
                                ) : null}
                              </div>
                            </div>
                          );
                        })}
                        <div className="journey-rail">
                          <div className="journey-connector" aria-hidden="true" />
                          <div className={`journey-node journey-node-end${overlay?.status === "COMPLETED" && !editing ? " journey-state-done" : ""}`}>
                            <span className="journey-node-action">End</span>
                            <strong>Journey complete</strong>
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>
                </>
              ) : (
                <div className="designer-empty">
                  <h2>Select a journey</h2>
                  <p className="mb-0">Choose a lifecycle journey from the list to view its steps.</p>
                </div>
              )}
            </section>
          </div>
        </div>
      ) : null}
    </AppShell>
  );
}
