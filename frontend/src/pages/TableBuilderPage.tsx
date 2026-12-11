import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate, useNavigate } from "react-router-dom";
import { createTable, fetchGroups, fetchTables } from "../api";
import type { FieldType, JournalKind, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

type FieldDraft = {
  key: string;
  label: string;
  type: FieldType;
  required: boolean;
  choices: string;
  referenceTableId: string;
  journalKind: JournalKind | "";
};

const fieldTypes: Array<{ value: FieldType; label: string }> = [
  { value: "TEXT", label: "Text" },
  { value: "NUMBER", label: "Number" },
  { value: "DATE", label: "Date" },
  { value: "DATE_TIME", label: "Date and time" },
  { value: "BOOLEAN", label: "True/false" },
  { value: "CHOICE", label: "Choice" },
  { value: "REFERENCE", label: "Reference" },
  { value: "JOURNAL", label: "Journal" },
];

function blankField(): FieldDraft {
  return {
    key: crypto.randomUUID(),
    label: "",
    type: "TEXT",
    required: true,
    choices: "",
    referenceTableId: "",
    journalKind: "",
  };
}

export function TableBuilderPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [applicationName, setApplicationName] = useState("Workspace");
  const [label, setLabel] = useState("");
  const [groupName, setGroupName] = useState("Employees");
  const [extendsTableId, setExtendsTableId] = useState("");
  const [numberPrefix, setNumberPrefix] = useState("");
  const [fields, setFields] = useState<FieldDraft[]>([blankField()]);
  const [groups, setGroups] = useState<string[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!user || user.role !== "ADMIN") {
      return;
    }
    fetchGroups()
      .then((loaded) => setGroups(loaded.map((group) => group.name)))
      .catch(() => setGroups([]));
    fetchTables()
      .then(setTables)
      .catch(() => setTables([]));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/tables" replace />;
  }

  function updateField(key: string, patch: Partial<FieldDraft>) {
    setFields((current) => current.map((field) => (field.key === key ? { ...field, ...patch } : field)));
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setSaving(true);
    try {
      const extendsTask = tables.find((table) => table.id === extendsTableId)?.extendsTask ?? false;
      const created = await createTable({
        applicationName: applicationName.trim(),
        label: label.trim(),
        groupName: groupName.trim(),
        extendsTableId: extendsTableId || undefined,
        numberPrefix: extendsTask ? numberPrefix.trim() : undefined,
        fields: fields.map((field) => ({
          label: field.label.trim(),
          type: field.type,
          required: field.required,
          choices: field.type === "CHOICE" ? field.choices.split(",").map((choice) => choice.trim()).filter(Boolean) : undefined,
          referenceTableId: field.type === "REFERENCE" ? field.referenceTableId : undefined,
          journalKind: field.type === "JOURNAL" && field.journalKind ? field.journalKind : undefined,
        })),
      });
      navigate(`/studio/tables/${created.id}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the table");
    } finally {
      setSaving(false);
    }
  }

  return (
    <AppShell workspace="studio">
      <p className="eyebrow">Developer Studio</p>
      <h1 className="h2 mb-2">Define a table</h1>
      <p className="text-secondary mb-4">Saving creates the database table, including the standard columns.</p>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <form className="panel" onSubmit={onSubmit}>
        <div className="row g-3">
          <div className="col-md-3">
            <label className="form-label" htmlFor="applicationName">Application</label>
            <input id="applicationName" className="form-control" value={applicationName} onChange={(event) => setApplicationName(event.target.value)} required />
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="tableLabel">Table name</label>
            <input id="tableLabel" className="form-control" value={label} onChange={(event) => setLabel(event.target.value)} required />
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="extendsTable">Extends</label>
            <select id="extendsTable" className="form-select" value={extendsTableId} onChange={(event) => setExtendsTableId(event.target.value)}>
              <option value="">Does not extend another table</option>
              {tables.map((table) => (
                <option key={table.id} value={table.id}>{table.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="groupName">Visible to group</label>
            <input id="groupName" className="form-control" list="groups" value={groupName} onChange={(event) => setGroupName(event.target.value)} required />
            <datalist id="groups">
              {groups.map((group) => (
                <option key={group} value={group} />
              ))}
            </datalist>
          </div>
          {tables.find((table) => table.id === extendsTableId)?.extendsTask ? (
            <div className="col-md-3">
              <label className="form-label" htmlFor="numberPrefix">Number prefix</label>
              <input id="numberPrefix" className="form-control" value={numberPrefix} onChange={(event) => setNumberPrefix(event.target.value)} required maxLength={6} />
            </div>
          ) : null}
        </div>
        <h2 className="h5 mt-4">Fields</h2>
        {fields.map((field, index) => (
          <div className="field-row" key={field.key}>
            <div>
              <label className="form-label" htmlFor={`label-${field.key}`}>Label</label>
              <input
                id={`label-${field.key}`}
                className="form-control"
                value={field.label}
                onChange={(event) => updateField(field.key, { label: event.target.value })}
                required
              />
            </div>
            <div>
              <label className="form-label" htmlFor={`type-${field.key}`}>Type</label>
              <select
                id={`type-${field.key}`}
                className="form-select"
                value={field.type}
                onChange={(event) => updateField(field.key, { type: event.target.value as FieldType })}
              >
                {fieldTypes.map((type) => (
                  <option key={type.value} value={type.value}>{type.label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="form-label" htmlFor={`details-${field.key}`}>Details</label>
              {field.type === "CHOICE" ? (
                <input
                  id={`details-${field.key}`}
                  className="form-control"
                  placeholder="Requested, Allocated"
                  value={field.choices}
                  onChange={(event) => updateField(field.key, { choices: event.target.value })}
                  required
                />
              ) : null}
              {field.type === "REFERENCE" ? (
                <select
                  id={`details-${field.key}`}
                  className="form-select"
                  value={field.referenceTableId}
                  onChange={(event) => updateField(field.key, { referenceTableId: event.target.value })}
                  required
                >
                  <option value="">Choose a table</option>
                  {tables.map((table) => (
                    <option key={table.id} value={table.id}>{table.label}</option>
                  ))}
                </select>
              ) : null}
              {field.type === "JOURNAL" ? (
                <select
                  id={`details-${field.key}`}
                  className="form-select"
                  value={field.journalKind}
                  onChange={(event) => updateField(field.key, { journalKind: event.target.value as JournalKind })}
                  required
                >
                  <option value="">Comments or work notes</option>
                  <option value="COMMENT">Comments</option>
                  <option value="WORK_NOTE">Work notes</option>
                </select>
              ) : null}
              {field.type !== "CHOICE" && field.type !== "REFERENCE" && field.type !== "JOURNAL" ? (
                <input id={`details-${field.key}`} className="form-control" value="" disabled />
              ) : null}
            </div>
            <label className="required-toggle">
              <input
                type="checkbox"
                checked={field.required}
                onChange={(event) => updateField(field.key, { required: event.target.checked })}
              />
              Required
            </label>
            <button
              className="btn btn-outline-secondary"
              type="button"
              disabled={fields.length === 1}
              onClick={() => setFields((current) => current.filter((item) => item.key !== field.key))}
            >
              Remove {index + 1}
            </button>
          </div>
        ))}
        <div className="d-flex gap-2 mt-3">
          <button className="btn btn-outline-secondary" type="button" onClick={() => setFields((current) => [...current, blankField()])}>
            Add field
          </button>
          <button className="btn btn-accent" type="submit" disabled={saving}>
            {saving ? "Creating…" : "Create table"}
          </button>
        </div>
      </form>
    </AppShell>
  );
}
