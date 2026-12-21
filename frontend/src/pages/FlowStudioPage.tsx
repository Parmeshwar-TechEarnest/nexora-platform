import { useEffect, useMemo, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import {
  fetchFlowNotifications,
  fetchFlowSlas,
  fetchFlowErrors,
  fetchFlows,
  fetchGroups,
  fetchRecords,
  fetchTable,
  fetchTables,
  saveFlow,
  testFlow,
} from "../api";
import type {
  DataRecord,
  DataTable,
  FlowErrorLog,
  FlowGraph,
  FlowNotificationTemplate,
  FlowSlaTemplate,
  FlowStepWrite,
  FlowTestRunResult,
  Group,
  TableSummary,
} from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

function emptyStep(action: FlowStepWrite["action"]): FlowStepWrite {
  if (action === "APPROVAL") {
    return { action: "APPROVAL", approverField: "Opened for" };
  }
  if (action === "NOTIFY") {
    return { action: "NOTIFY", notification: "", recipientField: "Opened for" };
  }
  if (action === "TASK") {
    return { action: "TASK", taskTable: "Incident", shortDescription: "Follow up", assignmentGroup: "" };
  }
  if (action === "SUBFLOW") {
    return { action: "SUBFLOW", subflow: "" };
  }
  return { action: "SET", taskTable: "", assignments: [{ field: "", value: "" }], updateExisting: true };
}

function toWrite(step: FlowGraph["steps"][number]): FlowStepWrite {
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
    assignments: step.assignments?.length ? step.assignments.map((row) => ({ ...row })) : [],
    subflow: step.subflow || "",
  };
}

export function FlowStudioPage() {
  const { user } = useAuth();
  const [flows, setFlows] = useState<FlowGraph[]>([]);
  const [selectedId, setSelectedId] = useState<string>("");
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [tableMeta, setTableMeta] = useState<DataTable | null>(null);
  const [groups, setGroups] = useState<Group[]>([]);
  const [templates, setTemplates] = useState<FlowNotificationTemplate[]>([]);
  const [slaTemplates, setSlaTemplates] = useState<FlowSlaTemplate[]>([]);
  const [sampleRecords, setSampleRecords] = useState<DataRecord[]>([]);
  const [sampleRecordId, setSampleRecordId] = useState("");
  const [testRun, setTestRun] = useState<FlowTestRunResult | null>(null);
  const [flowErrors, setFlowErrors] = useState<FlowErrorLog[]>([]);
  const [name, setName] = useState("");
  const [detail, setDetail] = useState("");
  const [tableLabel, setTableLabel] = useState("Incident");
  const [when, setWhen] = useState("AFTER_INSERT");
  const [conditionField, setConditionField] = useState("");
  const [conditionValue, setConditionValue] = useState("");
  const [steps, setSteps] = useState<FlowStepWrite[]>([emptyStep("APPROVAL"), emptyStep("NOTIFY")]);
  const [noticeName, setNoticeName] = useState("");
  const [noticeSubject, setNoticeSubject] = useState("");
  const [noticeBody, setNoticeBody] = useState("");
  const [slaName, setSlaName] = useState("");
  const [slaStartField, setSlaStartField] = useState("State");
  const [slaStartValue, setSlaStartValue] = useState("New");
  const [slaPauseField, setSlaPauseField] = useState("State");
  const [slaPauseValue, setSlaPauseValue] = useState("On Hold");
  const [slaDurationMinutes, setSlaDurationMinutes] = useState(240);
  const [slaSchedule, setSlaSchedule] = useState("24x7");
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [testBusy, setTestBusy] = useState(false);

  const selected = useMemo(() => flows.find((flow) => flow.id === selectedId) ?? null, [flows, selectedId]);
  const sampleTableLabel = selected?.table || tableLabel;
  const sampleTableId = tables.find((entry) => entry.label === sampleTableLabel)?.id ?? "";

  function loadSelected(flow: FlowGraph | null) {
    setTestRun(null);
    if (!flow) {
      setName("");
      setDetail("");
      setTableLabel("Incident");
      setWhen("AFTER_INSERT");
      setConditionField("");
      setConditionValue("");
      setSteps([emptyStep("APPROVAL"), emptyStep("NOTIFY")]);
      return;
    }
    setName(flow.name);
    setDetail(flow.detail || "");
    setTableLabel(flow.table || "Incident");
    setWhen(flow.when || "AFTER_INSERT");
    setConditionField(flow.conditionField || "");
    setConditionValue(flow.conditionValue || "");
    setSteps(flow.steps.map(toWrite));
    const notify = flow.steps.find((step) => step.action === "NOTIFY");
    setNoticeName(notify?.notification || "");
  }

  async function reload() {
    const [loadedFlows, loadedTables, loadedGroups, loadedNotices, loadedSlas] = await Promise.all([
      fetchFlows(),
      fetchTables(),
      fetchGroups(),
      fetchFlowNotifications(),
      fetchFlowSlas(),
    ]);
    setFlows(loadedFlows);
    setTables(loadedTables);
    setGroups(loadedGroups);
    setTemplates(loadedNotices);
    setSlaTemplates(loadedSlas);
    const nextId = selectedId && loadedFlows.some((flow) => flow.id === selectedId)
      ? selectedId
      : loadedFlows[0]?.id ?? "";
    setSelectedId(nextId);
    loadSelected(loadedFlows.find((flow) => flow.id === nextId) ?? null);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load flows"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  useEffect(() => {
    const table = tables.find((entry) => entry.label === tableLabel);
    if (!table) {
      setTableMeta(null);
      return;
    }
    fetchTable(table.id).then(setTableMeta).catch(() => setTableMeta(null));
  }, [tableLabel, tables]);

  useEffect(() => {
    if (!sampleTableId) {
      setSampleRecords([]);
      setSampleRecordId("");
      return;
    }
    fetchRecords(sampleTableId)
      .then((records) => {
        setSampleRecords(records);
        setSampleRecordId((current) => records.some((record) => record.id === current)
          ? current
          : records[0]?.id ?? "");
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load sample records"));
  }, [sampleTableId]);

  useEffect(() => {
    if (!selectedId) {
      setFlowErrors([]);
      return;
    }
    fetchFlowErrors(selectedId)
      .then(setFlowErrors)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load flow errors"));
  }, [selectedId]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  const fieldLabels = tableMeta?.fields.map((field) => field.label) ?? [];

  async function persist() {
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const notifications = noticeName.trim() && noticeSubject.trim()
        ? [{ name: noticeName.trim(), subject: noticeSubject.trim(), body: noticeBody }]
        : undefined;
      const slas = slaName.trim() && slaStartField.trim()
        ? [{
          name: slaName.trim(),
          table: tableLabel,
          startField: slaStartField.trim(),
          startValue: slaStartValue.trim(),
          pauseField: slaPauseField.trim(),
          pauseValue: slaPauseValue.trim(),
          durationMinutes: Number(slaDurationMinutes) || 60,
          schedule: slaSchedule.trim(),
        }]
        : undefined;
      const saved = await saveFlow({
        id: selectedId || undefined,
        name: name.trim(),
        detail,
        table: tableLabel,
        when,
        conditionField: conditionField || undefined,
        conditionValue,
        steps,
        notifications,
        slas,
      });
      await reload();
      setSelectedId(saved.id);
      loadSelected(saved);
      setMessage(`Saved ${saved.name}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save flow");
    } finally {
      setBusy(false);
    }
  }

  async function testSelectedFlow() {
    if (!selected || !sampleRecordId) {
      return;
    }
    setTestBusy(true);
    setError(null);
    setTestRun(null);
    try {
      setTestRun(await testFlow(selected.id, sampleRecordId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to test flow");
    } finally {
      setTestBusy(false);
    }
  }

  return (
    <AppShell workspace="studio">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Developer Studio</p>
          <h1 className="h2 mb-1">Flow builder</h1>
          <p className="text-secondary mb-0">
            Trigger, logic, and actions over the existing flow engine. Save a callable subflow, then reuse it from other flows.
          </p>
        </div>
        <Link className="btn btn-outline-secondary btn-sm" to="/studio">Studio home</Link>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {message ? <div className="alert alert-success" role="status">{message}</div> : null}
      <div className="d-flex flex-wrap gap-3" data-flow-builder="true">
        <section className="panel" style={{ minWidth: 220, flex: "0 0 240px" }} data-flow-list="true">
          <div className="d-flex justify-content-between align-items-center mb-2">
            <h2 className="h5 mb-0">Flows</h2>
            <button
              className="btn btn-outline-secondary btn-sm"
              type="button"
              onClick={() => {
                setSelectedId("");
                loadSelected(null);
                setName("");
              }}
            >
              New
            </button>
          </div>
          <ul className="list-unstyled mb-0">
            {flows.map((flow) => (
              <li key={flow.id} className="mb-2">
                <button
                  className={`btn btn-link p-0 ${flow.id === selectedId ? "fw-semibold" : ""}`}
                  type="button"
                  onClick={() => {
                    setSelectedId(flow.id);
                    loadSelected(flow);
                  }}
                >
                  {flow.name}
                </button>
                <div className="text-secondary small">{flow.table} · {flow.when}</div>
              </li>
            ))}
          </ul>
        </section>
        <section className="panel" style={{ flex: "1 1 420px", minWidth: 320 }}>
          <div className="mb-2">
            <label className="form-label" htmlFor="flow-name">Name</label>
            <input id="flow-name" className="form-control" value={name} onChange={(event) => setName(event.target.value)} />
          </div>
          <div className="mb-3">
            <label className="form-label" htmlFor="flow-detail">Detail</label>
            <input id="flow-detail" className="form-control" value={detail} onChange={(event) => setDetail(event.target.value)} />
          </div>
          <div className="border rounded p-3 mb-3" data-flow-trigger="true">
            <h2 className="h6">1. Trigger</h2>
            <div className="mb-2">
              <label className="form-label" htmlFor="flow-table">Table</label>
              <select id="flow-table" className="form-select" value={tableLabel} onChange={(event) => setTableLabel(event.target.value)}>
                {tables.map((table) => (
                  <option key={table.id} value={table.label}>{table.label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="form-label" htmlFor="flow-when">When</label>
              <select id="flow-when" className="form-select" value={when} onChange={(event) => setWhen(event.target.value)}>
                <option value="AFTER_INSERT">After create</option>
                <option value="AFTER_UPDATE">After update</option>
                <option value="CATALOG_SUBMIT">Catalog submit</option>
                <option value="SCHEDULE">Schedule</option>
                <option value="INBOUND_EMAIL">Inbound email</option>
                <option value="SUBFLOW">Callable subflow</option>
              </select>
            </div>
            {when === "CATALOG_SUBMIT" ? (
              <p className="text-secondary small mb-0 mt-2" data-flow-trigger-catalog="true">
                Catalog submit starts this flow on the request, fulfilment task, or produced record for this table.
              </p>
            ) : null}
            {when === "SCHEDULE" ? (
              <p className="text-secondary small mb-0 mt-2" data-flow-trigger-schedule="true">
                The daily scheduler creates a row on this table and starts the flow. Admin can also run it now.
              </p>
            ) : null}
            {when === "INBOUND_EMAIL" ? (
              <p className="text-secondary small mb-0 mt-2" data-flow-trigger-email="true">
                The inbound email stub creates a row on this table from the subject and body, then starts the flow.
              </p>
            ) : null}
          </div>
          <div className="border rounded p-3 mb-3" data-flow-logic="true">
            <h2 className="h6">2. Logic</h2>
            <p className="text-secondary small">Leave the field empty to always run.</p>
            <div className="mb-2">
              <label className="form-label" htmlFor="flow-condition-field">Only when field is</label>
              <select id="flow-condition-field" className="form-select" value={conditionField} onChange={(event) => setConditionField(event.target.value)}>
                <option value="">Always</option>
                {fieldLabels.map((label) => (
                  <option key={label} value={label}>{label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="form-label" htmlFor="flow-condition-value">Value</label>
              <input id="flow-condition-value" className="form-control" value={conditionValue} onChange={(event) => setConditionValue(event.target.value)} />
            </div>
          </div>
          <div className="border rounded p-3 mb-3" data-flow-actions="true">
            <h2 className="h6">3. Actions</h2>
            {steps.map((step, index) => (
              <div className="border rounded p-2 mb-2" key={`${step.action}-${index}`} data-flow-step={step.action}>
                <div className="d-flex justify-content-between mb-2">
                  <strong>{index + 1}. {step.action}</strong>
                  <button
                    className="btn btn-link btn-sm p-0"
                    type="button"
                    onClick={() => setSteps((current) => current.filter((_, i) => i !== index))}
                  >
                    Remove
                  </button>
                </div>
                {step.action === "APPROVAL" ? (
                  <div>
                    <label className="form-label">Approver field</label>
                    <select
                      className="form-select form-select-sm"
                      value={step.approverField || ""}
                      onChange={(event) => setSteps((current) => current.map((row, i) => (
                        i === index ? { ...row, approverField: event.target.value } : row
                      )))}
                    >
                      {fieldLabels.map((label) => (
                        <option key={label} value={label}>{label}</option>
                      ))}
                    </select>
                  </div>
                ) : null}
                {step.action === "NOTIFY" ? (
                  <>
                    <div className="mb-2">
                      <label className="form-label">Notification</label>
                      <select
                        className="form-select form-select-sm"
                        value={step.notification || ""}
                        onChange={(event) => {
                          const next = event.target.value;
                          setNoticeName(next);
                          const template = templates.find((entry) => entry.name === next);
                          if (template) {
                            setNoticeSubject(template.subject);
                            setNoticeBody(template.body);
                          }
                          setSteps((current) => current.map((row, i) => (
                            i === index ? { ...row, notification: next } : row
                          )));
                        }}
                      >
                        <option value="">Choose…</option>
                        {templates.map((template) => (
                          <option key={template.name} value={template.name}>{template.name}</option>
                        ))}
                      </select>
                    </div>
                    <div className="mb-2">
                      <label className="form-label">Recipient field</label>
                      <select
                        className="form-select form-select-sm"
                        value={step.recipientField || ""}
                        onChange={(event) => setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, recipientField: event.target.value } : row
                        )))}
                      >
                        {fieldLabels.map((label) => (
                          <option key={label} value={label}>{label}</option>
                        ))}
                      </select>
                    </div>
                    <div className="mb-2">
                      <label className="form-label" htmlFor="notice-name">Notification name</label>
                      <input id="notice-name" className="form-control form-control-sm" value={noticeName} onChange={(event) => {
                        setNoticeName(event.target.value);
                        setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, notification: event.target.value } : row
                        )));
                      }} />
                    </div>
                    <div className="mb-2">
                      <label className="form-label" htmlFor="notice-subject">Subject</label>
                      <input id="notice-subject" className="form-control form-control-sm" value={noticeSubject} onChange={(event) => setNoticeSubject(event.target.value)} />
                    </div>
                    <div>
                      <label className="form-label" htmlFor="notice-body">Body</label>
                      <textarea id="notice-body" className="form-control form-control-sm" rows={2} value={noticeBody} onChange={(event) => setNoticeBody(event.target.value)} />
                    </div>
                  </>
                ) : null}
                {step.action === "TASK" ? (
                  <>
                    <div className="mb-2">
                      <label className="form-label">Task table</label>
                      <select
                        className="form-select form-select-sm"
                        value={step.taskTable || ""}
                        onChange={(event) => setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, taskTable: event.target.value } : row
                        )))}
                      >
                        {tables.filter((table) => table.extendsTask).map((table) => (
                          <option key={table.id} value={table.label}>{table.label}</option>
                        ))}
                      </select>
                    </div>
                    <div className="mb-2">
                      <label className="form-label">Short description</label>
                      <input
                        className="form-control form-control-sm"
                        value={step.shortDescription || ""}
                        onChange={(event) => setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, shortDescription: event.target.value } : row
                        )))}
                      />
                    </div>
                    <div>
                      <label className="form-label">Assignment group</label>
                      <select
                        className="form-select form-select-sm"
                        value={step.assignmentGroup || ""}
                        onChange={(event) => setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, assignmentGroup: event.target.value } : row
                        )))}
                      >
                        <option value="">Choose…</option>
                        {groups.map((group) => (
                          <option key={group.id} value={group.name}>{group.name}</option>
                        ))}
                      </select>
                    </div>
                  </>
                ) : null}
                {step.action === "SUBFLOW" ? (
                  <div data-flow-subflow="true">
                    <label className="form-label">Callable subflow</label>
                    <select
                      className="form-select form-select-sm"
                      value={step.subflow || ""}
                      onChange={(event) => setSteps((current) => current.map((row, i) => (
                        i === index ? { ...row, subflow: event.target.value } : row
                      )))}
                    >
                      <option value="">Choose…</option>
                      {flows
                        .filter((flow) => flow.when === "SUBFLOW" && flow.table === tableLabel && flow.name !== name.trim())
                        .map((flow) => (
                          <option key={flow.id} value={flow.name}>{flow.name}</option>
                        ))}
                    </select>
                    <p className="text-secondary small mb-0 mt-2">
                      The shared steps run on this same record after the parent reaches this action.
                    </p>
                  </div>
                ) : null}
                {step.action === "SET" ? (
                  <>
                    <div className="mb-2">
                      <label className="form-label">Target table</label>
                      <select
                        className="form-select form-select-sm"
                        value={step.taskTable || ""}
                        onChange={(event) => setSteps((current) => current.map((row, i) => (
                          i === index ? { ...row, taskTable: event.target.value } : row
                        )))}
                      >
                        <option value="">Choose…</option>
                        {tables.map((table) => (
                          <option key={table.id} value={table.label}>{table.label}</option>
                        ))}
                      </select>
                    </div>
                    {(step.assignments ?? []).map((assignment, assignmentIndex) => (
                      <div className="d-flex gap-2 mb-2" key={assignmentIndex}>
                        <input
                          className="form-control form-control-sm"
                          placeholder="Field"
                          value={assignment.field}
                          onChange={(event) => setSteps((current) => current.map((row, i) => (
                            i === index
                              ? {
                                ...row,
                                assignments: (row.assignments ?? []).map((item, a) => (
                                  a === assignmentIndex ? { ...item, field: event.target.value } : item
                                )),
                              }
                              : row
                          )))}
                        />
                        <input
                          className="form-control form-control-sm"
                          placeholder="Value"
                          value={assignment.value}
                          onChange={(event) => setSteps((current) => current.map((row, i) => (
                            i === index
                              ? {
                                ...row,
                                assignments: (row.assignments ?? []).map((item, a) => (
                                  a === assignmentIndex ? { ...item, value: event.target.value } : item
                                )),
                              }
                              : row
                          )))}
                        />
                      </div>
                    ))}
                  </>
                ) : null}
              </div>
            ))}
            <div className="d-flex flex-wrap gap-2 mb-3">
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSteps((current) => [...current, emptyStep("APPROVAL")])}>Add approval</button>
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSteps((current) => [...current, emptyStep("NOTIFY")])}>Add notify</button>
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSteps((current) => [...current, emptyStep("TASK")])}>Add task</button>
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSteps((current) => [...current, emptyStep("SET")])}>Add set</button>
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSteps((current) => [...current, emptyStep("SUBFLOW")])}>Add subflow</button>
            </div>
            <div className="border rounded p-3 mb-3" data-flow-sla-designer="true">
              <h2 className="h6">4. SLA designer</h2>
              <p className="text-secondary small mb-2">Attach or update an SLA definition for {tableLabel} alongside this flow.</p>
              <div className="row g-2 mb-2">
                <div className="col-md-6">
                  <label className="form-label" htmlFor="sla-template-select">Existing SLA</label>
                  <select
                    id="sla-template-select"
                    className="form-select form-select-sm"
                    value={slaName}
                    onChange={(event) => {
                      const chosen = slaTemplates.find((entry) => entry.name === event.target.value);
                      setSlaName(event.target.value);
                      if (chosen) {
                        setSlaStartField(chosen.startField || "State");
                        setSlaStartValue(chosen.startValue || "");
                        setSlaPauseField(chosen.pauseField || "");
                        setSlaPauseValue(chosen.pauseValue || "");
                        setSlaDurationMinutes(chosen.durationMinutes || 60);
                        setSlaSchedule(chosen.schedule || "24x7");
                      }
                    }}
                  >
                    <option value="">New or none...</option>
                    {slaTemplates.map((sla) => (
                      <option key={sla.name} value={sla.name}>{sla.name} ({sla.table})</option>
                    ))}
                  </select>
                </div>
                <div className="col-md-6">
                  <label className="form-label" htmlFor="sla-name">SLA name</label>
                  <input id="sla-name" className="form-control form-control-sm" value={slaName} onChange={(event) => setSlaName(event.target.value)} placeholder="e.g. P1 Response SLA" />
                </div>
              </div>
              <div className="row g-2 mb-2">
                <div className="col-md-3">
                  <label className="form-label" htmlFor="sla-start-field">Start field</label>
                  <input id="sla-start-field" className="form-control form-control-sm" value={slaStartField} onChange={(event) => setSlaStartField(event.target.value)} />
                </div>
                <div className="col-md-3">
                  <label className="form-label" htmlFor="sla-start-value">Start value</label>
                  <input id="sla-start-value" className="form-control form-control-sm" value={slaStartValue} onChange={(event) => setSlaStartValue(event.target.value)} />
                </div>
                <div className="col-md-3">
                  <label className="form-label" htmlFor="sla-pause-field">Pause field</label>
                  <input id="sla-pause-field" className="form-control form-control-sm" value={slaPauseField} onChange={(event) => setSlaPauseField(event.target.value)} />
                </div>
                <div className="col-md-3">
                  <label className="form-label" htmlFor="sla-pause-value">Pause value</label>
                  <input id="sla-pause-value" className="form-control form-control-sm" value={slaPauseValue} onChange={(event) => setSlaPauseValue(event.target.value)} />
                </div>
              </div>
              <div className="row g-2">
                <div className="col-md-6">
                  <label className="form-label" htmlFor="sla-duration">Duration (minutes)</label>
                  <input id="sla-duration" type="number" min={1} className="form-control form-control-sm" value={slaDurationMinutes} onChange={(event) => setSlaDurationMinutes(Number(event.target.value))} />
                </div>
                <div className="col-md-6">
                  <label className="form-label" htmlFor="sla-schedule">Schedule</label>
                  <input id="sla-schedule" className="form-control form-control-sm" value={slaSchedule} onChange={(event) => setSlaSchedule(event.target.value)} />
                </div>
              </div>
            </div>
            <button className="btn btn-accent btn-sm" type="button" disabled={busy || !name.trim() || steps.length === 0} onClick={() => void persist()}>
              Save flow
            </button>
          </div>
          {selected ? <p className="text-secondary small mb-0">Engine id {selected.id}</p> : null}
        </section>
      </div>
      <section className="panel mt-3" data-flow-test-run="true">
        <h2 className="h5">Dry run</h2>
        <p className="text-secondary small">
          Test the saved flow against a readable record. Steps are previewed only; records, approvals, and notifications are not changed.
        </p>
        <div className="d-flex flex-wrap align-items-end gap-2 mb-3">
          <div style={{ minWidth: 280 }}>
            <label className="form-label" htmlFor="flow-sample-record">Sample {sampleTableLabel} record</label>
            <select
              id="flow-sample-record"
              className="form-select"
              value={sampleRecordId}
              onChange={(event) => setSampleRecordId(event.target.value)}
              disabled={!sampleRecords.length}
            >
              {sampleRecords.length ? sampleRecords.map((record) => (
                <option key={record.id} value={record.id}>
                  {record.values.number || record.values.short_description || record.id}
                </option>
              )) : <option value="">No readable records</option>}
            </select>
          </div>
          <button
            className="btn btn-outline-primary"
            type="button"
            disabled={!selected || !sampleRecordId || busy || testBusy}
            onClick={() => void testSelectedFlow()}
          >
            {testBusy ? "Testing…" : "Run dry run"}
          </button>
          {!selected ? <span className="text-secondary small">Save the flow before testing it.</span> : null}
        </div>
        {testRun ? (
          <div data-flow-test-results="true">
            <div className={`alert ${testRun.status === "PASSED" ? "alert-success" : testRun.status === "FAILED" ? "alert-danger" : "alert-secondary"}`}>
              <strong>{testRun.status}</strong> — {testRun.message}
            </div>
            {testRun.steps.length ? (
              <ol className="mb-0">
                {testRun.steps.map((step) => (
                  <li key={`${step.index}-${step.action}`} className="mb-2">
                    <strong>{step.action}</strong> — {step.status}
                    {step.detail ? <div className="text-secondary small">{step.detail}</div> : null}
                    {step.error ? <div className="text-danger small">{step.error}</div> : null}
                  </li>
                ))}
              </ol>
            ) : <p className="mb-0 text-secondary small">This flow has no steps to test.</p>}
          </div>
        ) : null}
      </section>
      {selected ? (
        <section className="panel mt-3" data-flow-error-log="true">
          <h2 className="h5">Recent execution errors</h2>
          {flowErrors.length ? (
            <ul className="list-unstyled mb-0">
              {flowErrors.map((entry) => (
                <li key={entry.id} className="border-top py-2">
                  <div className="d-flex flex-wrap justify-content-between gap-2">
                    <strong>Step {entry.stepIndex + 1}: {entry.action}</strong>
                    <time className="text-secondary small" dateTime={entry.createdAt}>
                      {new Date(entry.createdAt).toLocaleString()}
                    </time>
                  </div>
                  <div className="text-danger small">{entry.message}</div>
                  <div className="text-secondary small">Record {entry.recordId}</div>
                </li>
              ))}
            </ul>
          ) : <p className="mb-0 text-secondary small">No execution errors recorded for this flow.</p>}
        </section>
      ) : null}
    </AppShell>
  );
}
