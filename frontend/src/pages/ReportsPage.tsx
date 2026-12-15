import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import { createReport, deleteReport, exportReportCsv, fetchReports, fetchTable, fetchTables, openReport } from "../api";
import type { DataTable, FieldDefinition, ReportCondition, ReportRun, ReportSummary, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";
import { needsValue, operatorsFor, type Operator } from "../listQuery";

export function ReportsPage() {
  const { user } = useAuth();
  const [reports, setReports] = useState<ReportSummary[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [selectedTable, setSelectedTable] = useState<DataTable | null>(null);
  const [selected, setSelected] = useState<ReportRun | null>(null);
  const [name, setName] = useState("");
  const [tableId, setTableId] = useState("");
  const [conditionField, setConditionField] = useState("");
  const [conditionOperator, setConditionOperator] = useState<Operator>("contains");
  const [conditionValue, setConditionValue] = useState("");
  const [conditionOr, setConditionOr] = useState(false);
  const [conditions, setConditions] = useState<ReportCondition[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const filterable = useMemo(
    () => (selectedTable?.fields ?? []).filter((field) => field.type !== "JOURNAL"),
    [selectedTable],
  );

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchReports(), fetchTables()])
      .then(([listed, dictionary]) => {
        setReports(listed);
        setTables(dictionary);
        if (dictionary.length > 0) {
          setTableId(dictionary[0].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load reports"));
  }, [user]);

  useEffect(() => {
    if (!tableId) {
      setSelectedTable(null);
      return;
    }
    fetchTable(tableId)
      .then((table) => {
        setSelectedTable(table);
        const first = table.fields.find((field) => field.type !== "JOURNAL");
        if (first) {
          setConditionField(first.name);
          setConditionOperator(operatorsFor(first)[0]);
        } else {
          setConditionField("");
        }
        setConditionValue("");
        setConditionOr(false);
        setConditions([]);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load the table"));
  }, [tableId]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  const conditionFieldDef = filterable.find((field) => field.name === conditionField) ?? null;

  function addCondition() {
    if (!conditionFieldDef) {
      return;
    }
    if (needsValue(conditionOperator) && !conditionValue.trim()) {
      setError("Enter a value to filter by");
      return;
    }
    setError(null);
    setConditions((current) => [
      ...current,
      {
        field: conditionField,
        operator: conditionOperator,
        value: needsValue(conditionOperator) ? conditionValue.trim() : "",
        or: current.length > 0 && conditionOr,
      },
    ]);
    setConditionValue("");
    setConditionOr(false);
  }

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await createReport({ name: name.trim(), tableId, conditions });
      setReports((current) => [...current, saved].sort((left, right) => left.name.localeCompare(right.name)));
      setName("");
      setConditions([]);
      setSelected(await openReport(saved.id));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the report");
    } finally {
      setSaving(false);
    }
  }

  async function onOpen(report: ReportSummary) {
    setError(null);
    try {
      setSelected(await openReport(report.id));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to open the report");
    }
  }

  async function onExport(report: ReportSummary | ReportRun) {
    setError(null);
    try {
      const blob = await exportReportCsv(report.id);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `${report.name.replace(/[^\w\-]+/g, "_") || "report"}.csv`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to export the report");
    }
  }

  async function onRemove(report: ReportSummary) {
    setError(null);
    try {
      await deleteReport(report.id);
      setReports((current) => current.filter((item) => item.id !== report.id));
      if (selected?.id === report.id) {
        setSelected(null);
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to remove the report");
    }
  }

  function describe(condition: ReportCondition, fields: FieldDefinition[]) {
    const label = fields.find((field) => field.name === condition.field)?.label ?? condition.field;
    return needsValue(condition.operator as Operator)
      ? `${label} ${condition.operator} ${condition.value}`
      : `${label} ${condition.operator}`;
  }

  function describeJoin(condition: ReportCondition, index: number): string {
    if (index === 0) {
      return "";
    }
    return condition.or ? "OR " : "AND ";
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>Reports</h1>
        </div>
        <p className="hr-banner-note">Save a filtered count for a table, open it again later, and export the matching rows as CSV. Only rows you can read are included.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <form className="panel" onSubmit={(event) => void onCreate(event)}>
        <h2 className="h5">Save a report</h2>
        <div className="row g-2 align-items-end">
          <div className="col-md-4">
            <label className="form-label" htmlFor="report-name">Name</label>
            <input id="report-name" className="form-control form-control-sm" value={name} onChange={(event) => setName(event.target.value)} />
          </div>
          <div className="col-md-5">
            <label className="form-label" htmlFor="report-table">Table</label>
            <select id="report-table" className="form-select form-select-sm" value={tableId} onChange={(event) => setTableId(event.target.value)}>
              {tables.map((table) => (
                <option key={table.id} value={table.id}>{table.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-3">
            <button className="btn btn-accent btn-sm w-100" type="submit" disabled={saving || !tableId}>{saving ? "Saving…" : "Save report"}</button>
          </div>
        </div>
        <div className="row g-2 align-items-end mt-2">
          <div className="col-md-2">
            <label className="form-label" htmlFor="report-junction">Join</label>
            <select
              id="report-junction"
              className="form-select form-select-sm"
              data-filter-junction="true"
              value={conditions.length === 0 ? "and" : (conditionOr ? "or" : "and")}
              disabled={conditions.length === 0}
              onChange={(event) => setConditionOr(event.target.value === "or")}
            >
              <option value="and">AND</option>
              <option value="or">OR</option>
            </select>
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="report-field">Field</label>
            <select
              id="report-field"
              className="form-select form-select-sm"
              value={conditionField}
              onChange={(event) => {
                const next = event.target.value;
                setConditionField(next);
                const field = filterable.find((item) => item.name === next);
                if (field) {
                  setConditionOperator(operatorsFor(field)[0]);
                }
              }}
              disabled={filterable.length === 0}
            >
              {filterable.map((field) => (
                <option key={field.name} value={field.name}>{field.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-2">
            <label className="form-label" htmlFor="report-operator">Operator</label>
            <select
              id="report-operator"
              className="form-select form-select-sm"
              value={conditionOperator}
              onChange={(event) => setConditionOperator(event.target.value as Operator)}
              disabled={!conditionFieldDef}
            >
              {(conditionFieldDef ? operatorsFor(conditionFieldDef) : ["contains"]).map((operator) => (
                <option key={operator} value={operator}>{operator}</option>
              ))}
            </select>
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="report-value">Value</label>
            <input
              id="report-value"
              className="form-control form-control-sm"
              value={conditionValue}
              onChange={(event) => setConditionValue(event.target.value)}
              disabled={!conditionFieldDef || !needsValue(conditionOperator)}
              placeholder={needsValue(conditionOperator) ? "Filter value" : "Not needed"}
            />
          </div>
          <div className="col-md-2">
            <button className="btn btn-outline-secondary btn-sm w-100" type="button" onClick={addCondition} disabled={!conditionFieldDef}>
              Add filter
            </button>
          </div>
        </div>
        {conditions.length > 0 ? (
          <ul className="mt-3 mb-0" data-filter-breadcrumb="true">
            {conditions.map((condition, index) => (
              <li key={`${condition.field}-${index}`}>
                {describeJoin(condition, index)}
                {describe(condition, filterable)}{" "}
                <button
                  className="btn btn-link btn-sm p-0"
                  type="button"
                  onClick={() => setConditions((current) => current
                    .filter((_, item) => item !== index)
                    .map((item, itemIndex) => (itemIndex === 0 ? { ...item, or: false } : item)))}
                >
                  Remove
                </button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-muted small mt-3 mb-0">No filter yet — the report counts every row you can read on that table. AND/OR groups match the list filter bar.</p>
        )}
      </form>
      <section className="panel">
        <h2 className="h5">Saved reports</h2>
        <ul className="hr-cases">
          {reports.map((report) => (
            <li key={report.id}>
              <div className="op-instance">
                <div>
                  <strong>{report.name}</strong>
                  <span className="hr-case-for">{report.tableLabel}</span>
                  {report.conditions?.length ? (
                    <span className="hr-case-for">
                      {report.conditions.map((condition, index) => `${index === 0 ? "" : condition.or ? " OR " : " AND "}${condition.field} ${condition.operator} ${condition.value}`).join("")}
                    </span>
                  ) : null}
                </div>
                <div className="d-flex gap-2">
                  <button className="btn btn-sm btn-accent" type="button" onClick={() => void onOpen(report)}>Open</button>
                  <button className="btn btn-sm btn-outline-secondary" type="button" onClick={() => void onExport(report)}>CSV</button>
                  <button className="btn btn-sm btn-outline-danger" type="button" onClick={() => void onRemove(report)}>Remove</button>
                </div>
              </div>
            </li>
          ))}
          {reports.length === 0 ? <li className="text-muted">No reports yet.</li> : null}
        </ul>
      </section>
      {selected ? (
        <section className="panel">
          <h2 className="h5">{selected.name}</h2>
          <p className="mb-1">{selected.tableLabel}</p>
          {selected.conditions?.length ? (
            <p className="text-muted small">
              Filter: {selected.conditions.map((condition) => `${condition.field} ${condition.operator} ${condition.value}`).join("; ")}
            </p>
          ) : null}
          <p className="display-6 mb-1">{selected.count}</p>
          <p className="text-muted small">Counted {new Date(selected.ranAt).toLocaleString()} from rows you can read.</p>
          <button className="btn btn-sm btn-outline-secondary" type="button" onClick={() => void onExport(selected)}>Download CSV</button>
        </section>
      ) : null}
    </AppShell>
  );
}
