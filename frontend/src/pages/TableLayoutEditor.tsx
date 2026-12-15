import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { fetchTable, saveForm, saveListLayout, saveRelatedLists } from "../api";
import type { DataTable, FieldDefinition, FormLayout, ListLayout, RelatedListDefinition, TableSummary } from "../api";

type SectionDraft = { key: string; name: string; fields: string[]; annotation: string };
type RelatedDraft = { key: string; label: string; relatedTableId: string; referenceField: string };

export function TableLayoutEditor({
  table,
  tables,
  form,
  list,
  related,
  onSaved,
}: {
  table: DataTable;
  tables: TableSummary[];
  form: FormLayout;
  list: ListLayout;
  related: RelatedListDefinition[];
  onSaved: () => Promise<void>;
}) {
  const [sections, setSections] = useState<SectionDraft[]>([]);
  const [columns, setColumns] = useState<string[]>([]);
  const [sortField, setSortField] = useState("");
  const [sortDirection, setSortDirection] = useState<"ASC" | "DESC">("ASC");
  const [filterField, setFilterField] = useState("");
  const [filterValue, setFilterValue] = useState("");
  const [lists, setLists] = useState<RelatedDraft[]>([]);
  const [referenceFields, setReferenceFields] = useState<Record<string, FieldDefinition[]>>({});
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    setSections(form.sections.map((section) => ({
      key: crypto.randomUUID(),
      name: section.name,
      fields: [...section.fields],
      annotation: section.annotation ?? "",
    })));
    setColumns([...list.columns]);
    setSortField(list.sortField ?? "");
    setSortDirection(list.sortDirection);
    setFilterField(list.filterField ?? "");
    setFilterValue(list.filterValue ?? "");
    setLists(related.map((item) => ({
      key: crypto.randomUUID(),
      label: item.label,
      relatedTableId: item.relatedTableId,
      referenceField: item.referenceField,
    })));
  }, [form, list, related]);

  const byName = new Map(table.fields.map((field) => [field.name, field]));
  const placed = new Set(sections.flatMap((section) => section.fields));
  const unused = table.fields.filter((field) => !placed.has(field.name));
  const sortable = columns.filter((name) => byName.get(name)?.type !== "JOURNAL");

  const relatedTableIds = lists.map((item) => item.relatedTableId).filter(Boolean).join(",");

  useEffect(() => {
    const ids = relatedTableIds ? relatedTableIds.split(",") : [];
    Promise.all([...new Set(ids)].map(async (id) => {
      const loaded = await fetchTable(id);
      return [id, loaded.fields.filter((field) => field.type === "REFERENCE" && field.referenceTableId === table.id)] as const;
    }))
      .then((pairs) => setReferenceFields(Object.fromEntries(pairs)))
      .catch(() => setReferenceFields({}));
  }, [relatedTableIds, table.id]);

  function move(items: string[], index: number, direction: -1 | 1): string[] {
    const next = [...items];
    const target = index + direction;
    if (target < 0 || target >= next.length) {
      return next;
    }
    const [item] = next.splice(index, 1);
    next.splice(target, 0, item);
    return next;
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      await saveForm(table.id, {
        sections: sections.map((section) => ({
          name: section.name.trim(),
          fields: section.fields,
          annotation: section.annotation.trim() || null,
        })),
      });
      await saveListLayout(table.id, {
        columns,
        sortField: sortField || null,
        sortDirection,
        filterField: filterField || null,
        filterValue: filterValue.trim() || null,
      });
      await saveRelatedLists(table.id, lists.map((item) => ({
        label: item.label.trim(),
        relatedTableId: item.relatedTableId,
        referenceField: item.referenceField,
      })));
      await onSaved();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the layout");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="panel layout-config-shell" onSubmit={onSubmit}>
      <div className="layout-config-head">
        <div>
          <h2 className="h5 mb-1">Form, list & related lists</h2>
          <p className="text-secondary mb-0">Configure create/update form sections, list columns, and related tabs — same idea as CRM list/record layout.</p>
        </div>
        <button className="btn btn-accent" type="submit" disabled={saving}>{saving ? "Saving…" : "Save layout"}</button>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <h3 className="layout-config-title">Form sections</h3>
      {sections.map((section, sectionIndex) => (
        <div className="layout-config-card" key={section.key}>
          <div className="row g-2 align-items-end">
            <div className="col-md-6">
              <label className="form-label" htmlFor={`section-${section.key}`}>Section</label>
              <input
                id={`section-${section.key}`}
                className="form-control"
                value={section.name}
                onChange={(event) => setSections((current) => current.map((item) => item.key === section.key ? { ...item, name: event.target.value } : item))}
                required
              />
            </div>
            <div className="col-md-6 d-flex gap-2">
              <button className="btn btn-outline-secondary" type="button" onClick={() => setSections((current) => move(current.map((item) => item.key), sectionIndex, -1).map((key) => current.find((item) => item.key === key)!))}>Up</button>
              <button className="btn btn-outline-secondary" type="button" onClick={() => setSections((current) => move(current.map((item) => item.key), sectionIndex, 1).map((key) => current.find((item) => item.key === key)!))}>Down</button>
              <button className="btn btn-outline-secondary" type="button" disabled={sections.length === 1} onClick={() => setSections((current) => current.filter((item) => item.key !== section.key))}>Remove</button>
            </div>
            <div className="col-12">
              <label className="form-label" htmlFor={`annotation-${section.key}`}>Section annotation</label>
              <textarea
                id={`annotation-${section.key}`}
                className="form-control"
                rows={2}
                placeholder="Optional note shown above this section’s fields"
                value={section.annotation}
                onChange={(event) => setSections((current) => current.map((item) => item.key === section.key ? { ...item, annotation: event.target.value } : item))}
              />
            </div>
          </div>
          <ul className="mt-3 mb-2">
            {section.fields.map((name, fieldIndex) => (
              <li className="d-flex gap-2 align-items-center mb-2" key={name}>
                <span className="flex-grow-1">{byName.get(name)?.label ?? name}</span>
                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSections((current) => current.map((item) => item.key === section.key ? { ...item, fields: move(item.fields, fieldIndex, -1) } : item))}>Up</button>
                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSections((current) => current.map((item) => item.key === section.key ? { ...item, fields: move(item.fields, fieldIndex, 1) } : item))}>Down</button>
                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setSections((current) => current.map((item) => item.key === section.key ? { ...item, fields: item.fields.filter((field) => field !== name) } : item))}>Remove</button>
              </li>
            ))}
          </ul>
          <select
            className="form-select"
            value=""
            onChange={(event) => {
              const name = event.target.value;
              if (!name) {
                return;
              }
              setSections((current) => current.map((item) => item.key === section.key ? { ...item, fields: [...item.fields, name] } : item));
            }}
          >
            <option value="">Add a field</option>
            {unused.map((field) => (
              <option key={field.name} value={field.name}>{field.label}</option>
            ))}
          </select>
        </div>
      ))}
      <button className="btn btn-outline-secondary" type="button" onClick={() => setSections((current) => [...current, { key: crypto.randomUUID(), name: "", fields: [], annotation: "" }])}>
        Add section
      </button>

      <h3 className="layout-config-title">List view columns</h3>
      <p className="text-secondary small">Order and visibility for the table list. Sort and default filter apply when the list opens.</p>
      <ul className="layout-config-list mb-2">
        {columns.map((name, index) => (
          <li className="layout-config-row" key={name}>
            <span className="flex-grow-1">{byName.get(name)?.label ?? name}</span>
            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setColumns((current) => move(current, index, -1))}>Up</button>
            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setColumns((current) => move(current, index, 1))}>Down</button>
            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setColumns((current) => current.filter((column) => column !== name))}>Remove</button>
          </li>
        ))}
      </ul>
      <select
        className="form-select mb-3"
        value=""
        onChange={(event) => {
          const name = event.target.value;
          if (name) {
            setColumns((current) => [...current, name]);
          }
        }}
      >
        <option value="">Add a column</option>
        {table.fields.filter((field) => !columns.includes(field.name)).map((field) => (
          <option key={field.name} value={field.name}>{field.label}</option>
        ))}
      </select>
      <div className="row g-3">
        <div className="col-md-4">
          <label className="form-label" htmlFor="sortField">Sort by</label>
          <select id="sortField" className="form-select" value={sortField} onChange={(event) => setSortField(event.target.value)}>
            <option value="">Choose a column</option>
            {sortable.map((name) => (
              <option key={name} value={name}>{byName.get(name)?.label ?? name}</option>
            ))}
          </select>
        </div>
        <div className="col-md-2">
          <label className="form-label" htmlFor="sortDirection">Direction</label>
          <select id="sortDirection" className="form-select" value={sortDirection} onChange={(event) => setSortDirection(event.target.value as "ASC" | "DESC")}>
            <option value="ASC">Ascending</option>
            <option value="DESC">Descending</option>
          </select>
        </div>
        <div className="col-md-3">
          <label className="form-label" htmlFor="filterField">Filter field</label>
          <select id="filterField" className="form-select" value={filterField} onChange={(event) => setFilterField(event.target.value)}>
            <option value="">No filter</option>
            {table.fields.filter((field) => field.type !== "JOURNAL").map((field) => (
              <option key={field.name} value={field.name}>{field.label}</option>
            ))}
          </select>
        </div>
        <div className="col-md-3">
          <label className="form-label" htmlFor="filterValue">Filter value</label>
          <input id="filterValue" className="form-control" value={filterValue} onChange={(event) => setFilterValue(event.target.value)} />
        </div>
      </div>

      <h3 className="layout-config-title">Related lists</h3>
      {lists.map((item) => (
        <div className="row g-2 mb-2" key={item.key}>
          <div className="col-md-3">
            <input className="form-control" placeholder="Label" value={item.label} onChange={(event) => setLists((current) => current.map((row) => row.key === item.key ? { ...row, label: event.target.value } : row))} required />
          </div>
          <div className="col-md-4">
            <select className="form-select" value={item.relatedTableId} onChange={(event) => setLists((current) => current.map((row) => row.key === item.key ? { ...row, relatedTableId: event.target.value, referenceField: "" } : row))} required>
              <option value="">Related table</option>
              {tables.map((itemTable) => (
                <option key={itemTable.id} value={itemTable.id}>{itemTable.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-4">
            <select className="form-select" value={item.referenceField} onChange={(event) => setLists((current) => current.map((row) => row.key === item.key ? { ...row, referenceField: event.target.value } : row))} required>
              <option value="">Reference field</option>
              {(referenceFields[item.relatedTableId] ?? []).map((field) => (
                <option key={field.name} value={field.name}>{field.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-1">
            <button className="btn btn-outline-secondary" type="button" onClick={() => setLists((current) => current.filter((row) => row.key !== item.key))}>Remove</button>
          </div>
        </div>
      ))}
      <button className="btn btn-outline-secondary" type="button" onClick={() => setLists((current) => [...current, { key: crypto.randomUUID(), label: "", relatedTableId: "", referenceField: "" }])}>
        Add related list
      </button>
      <div className="layout-config-footer">
        <button className="btn btn-accent" type="submit" disabled={saving}>{saving ? "Saving…" : "Save layout"}</button>
      </div>
    </form>
  );
}
