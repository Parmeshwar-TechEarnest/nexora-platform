import { useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import { deleteListFilter, fetchSavedFilters, renameListFilter, saveListFilter } from "../api";
import type { DataRecord, FieldDefinition, SavedFilter } from "../api";
import { describe, filterRecords, needsValue, operatorsFor, sortRecords, toCsv } from "../listQuery";
import type { CellText, Condition, Operator, SortState } from "../listQuery";

type Props = {
  tableId: string;
  title: string;
  fields: FieldDefinition[];
  columns: FieldDefinition[];
  records: DataRecord[];
  cell: CellText;
  initialSort: SortState;
  canDelete: boolean;
  onNew: () => void;
  onOpen: (record: DataRecord) => void;
  onDelete: (ids: string[]) => Promise<void>;
  tools?: ReactNode;
  extra?: ReactNode;
};

const pageSizes = [10, 20, 50, 100];

export function ListView({ tableId, title, fields, columns, records, cell, initialSort, canDelete, onNew, onOpen, onDelete, tools, extra }: Props) {
  const filterable = useMemo(() => fields.filter((field) => field.type !== "JOURNAL"), [fields]);
  const [conditions, setConditions] = useState<Condition[]>([]);
  const [search, setSearch] = useState("");
  const [sort, setSort] = useState<SortState>(initialSort);
  const [pageSize, setPageSize] = useState(20);
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [filterOpen, setFilterOpen] = useState(false);
  const [draftField, setDraftField] = useState(filterable[0]?.name ?? "");
  const [draftOperator, setDraftOperator] = useState<Operator>(() => (filterable[0] ? operatorsFor(filterable[0])[0] : "contains"));
  const [draftValue, setDraftValue] = useState("");
  const [nextId, setNextId] = useState(1);
  const [message, setMessage] = useState<string | null>(null);
  const [saved, setSaved] = useState<SavedFilter[]>([]);
  const [filterName, setFilterName] = useState("");
  const [renamingId, setRenamingId] = useState<string | null>(null);

  useEffect(() => {
    setSort(initialSort);
  }, [initialSort.field, initialSort.direction]);

  useEffect(() => {
    fetchSavedFilters(tableId).then(setSaved).catch(() => setSaved([]));
  }, [tableId]);

  const draft = filterable.find((field) => field.name === draftField);
  const operators = draft ? operatorsFor(draft) : [];

  const visible = useMemo(() => {
    const filtered = filterRecords(records, fields, conditions, search, columns, cell);
    return sortRecords(filtered, fields, sort, cell);
  }, [records, fields, conditions, search, columns, cell, sort]);

  const pages = Math.max(1, Math.ceil(visible.length / pageSize));
  const current = Math.min(page, pages - 1);
  const start = current * pageSize;
  const rows = visible.slice(start, start + pageSize);
  const allOnPage = rows.length > 0 && rows.every((record) => selected.has(record.id));

  useEffect(() => {
    setPage(0);
  }, [conditions, search, sort, pageSize]);

  useEffect(() => {
    const present = new Set(records.map((record) => record.id));
    setSelected((currentSelected) => {
      const kept = [...currentSelected].filter((id) => present.has(id));
      return kept.length === currentSelected.size ? currentSelected : new Set(kept);
    });
  }, [records]);

  function chooseField(name: string) {
    setDraftField(name);
    const field = filterable.find((item) => item.name === name);
    const first = field ? operatorsFor(field)[0] : "contains";
    setDraftOperator(first);
    setDraftValue("");
  }

  function addCondition() {
    if (!draft) {
      return;
    }
    if (needsValue(draftOperator) && draftValue.trim() === "") {
      setMessage("Enter a value to filter by");
      return;
    }
    setMessage(null);
    setConditions((existing) => [...existing, { id: nextId, field: draft.name, operator: draftOperator, value: needsValue(draftOperator) ? draftValue.trim() : "" }]);
    setNextId((value) => value + 1);
    setDraftValue("");
  }

  function remember() {
    const name = filterName.trim();
    if (name === "") {
      setMessage("Name is required");
      return;
    }
    if (renamingId) {
      setMessage(null);
      void renameListFilter(tableId, renamingId, name)
        .then((updated) => {
          setSaved((current) => current.map((item) => (item.id === updated.id ? updated : item)).sort((left, right) => left.name.localeCompare(right.name)));
          setFilterName("");
          setRenamingId(null);
        })
        .catch((caught: unknown) => setMessage(caught instanceof Error ? caught.message : "Unable to rename the filter"));
      return;
    }
    if (conditions.length === 0) {
      setMessage("Add a filter first");
      return;
    }
    setMessage(null);
    void saveListFilter(tableId, {
      name,
      conditions: conditions.map((condition) => ({ field: condition.field, operator: condition.operator, value: condition.value })),
    })
      .then((created) => {
        setSaved((current) => [...current, created].sort((left, right) => left.name.localeCompare(right.name)));
        setFilterName("");
      })
      .catch((caught: unknown) => setMessage(caught instanceof Error ? caught.message : "Unable to save the filter"));
  }

  function applySaved(filter: SavedFilter) {
    setConditions(filter.conditions.map((condition, index) => ({
      id: nextId + index,
      field: condition.field,
      operator: condition.operator as Operator,
      value: condition.value,
    })));
    setNextId((value) => value + filter.conditions.length);
    setMessage(null);
  }

  function beginRename(filter: SavedFilter) {
    setRenamingId(filter.id);
    setFilterName(filter.name);
    setFilterOpen(true);
    setMessage(null);
  }

  function removeSaved(filter: SavedFilter) {
    if (!window.confirm(`Remove the filter ${filter.name}?`)) {
      return;
    }
    setMessage(null);
    void deleteListFilter(tableId, filter.id)
      .then(() => {
        setSaved((current) => current.filter((item) => item.id !== filter.id));
        if (renamingId === filter.id) {
          setRenamingId(null);
          setFilterName("");
        }
      })
      .catch((caught: unknown) => setMessage(caught instanceof Error ? caught.message : "Unable to remove the filter"));
  }

  function toggleSort(field: FieldDefinition) {
    if (field.type === "JOURNAL") {
      return;
    }
    setSort((existing) => (
      existing.field === field.name
        ? { field: field.name, direction: existing.direction === "ASC" ? "DESC" : "ASC" }
        : { field: field.name, direction: "ASC" }
    ));
  }

  function toggleRow(id: string) {
    setSelected((existing) => {
      const next = new Set(existing);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  }

  function togglePage() {
    setSelected((existing) => {
      const next = new Set(existing);
      for (const record of rows) {
        if (allOnPage) {
          next.delete(record.id);
        } else {
          next.add(record.id);
        }
      }
      return next;
    });
  }

  function exportRows() {
    const source = selected.size > 0 ? visible.filter((record) => selected.has(record.id)) : visible;
    const blob = new Blob([toCsv(source, columns, cell)], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `${title.toLowerCase().replace(/[^a-z0-9]+/g, "-")}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }

  async function runAction(action: string) {
    setMessage(null);
    if (action === "export") {
      exportRows();
    }
    if (action === "delete") {
      const ids = [...selected];
      if (ids.length === 0 || !window.confirm(`Delete ${ids.length} selected ${ids.length === 1 ? "record" : "records"}?`)) {
        return;
      }
      try {
        await onDelete(ids);
        setSelected(new Set());
      } catch (caught) {
        setMessage(caught instanceof Error ? caught.message : "Unable to delete the records");
      }
    }
  }

  const rangeStart = visible.length === 0 ? 0 : start + 1;
  const rangeEnd = Math.min(start + pageSize, visible.length);

  return (
    <section className="sn-list">
      <div className="list-banner">
        <div className="sn-list-title">
          <h1>{title}</h1>
          <span className="sn-count">{records.length}</span>
        </div>
        <div className="sn-list-tools">
          <input
            className="form-control form-control-sm sn-list-search"
            placeholder="Search this list"
            aria-label="Search this list"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          <button className="btn btn-outline-secondary btn-sm" type="button" aria-expanded={filterOpen} onClick={() => setFilterOpen((open) => !open)}>
            Filter
          </button>
          <select
            className="form-select form-select-sm sn-actions"
            aria-label="Actions on selected rows"
            value=""
            onChange={(event) => void runAction(event.target.value)}
          >
            <option value="">Actions on selected rows…</option>
            <option value="export">{selected.size > 0 ? "Export selected (CSV)" : "Export all rows (CSV)"}</option>
            {canDelete ? <option value="delete" disabled={selected.size === 0}>Delete</option> : null}
          </select>
          {tools}
          <button className="btn btn-accent btn-sm" type="button" onClick={onNew}>New</button>
        </div>
      </div>
      {filterOpen ? (
        <div className="sn-filter-panel">
          <select className="form-select form-select-sm" aria-label="Filter field" value={draftField} onChange={(event) => chooseField(event.target.value)}>
            {filterable.map((field) => <option key={field.name} value={field.name}>{field.label}</option>)}
          </select>
          <select className="form-select form-select-sm" aria-label="Filter operator" value={draftOperator} onChange={(event) => setDraftOperator(event.target.value as Operator)}>
            {operators.map((operator) => <option key={operator} value={operator}>{operator}</option>)}
          </select>
          {needsValue(draftOperator) ? (
            draft?.type === "CHOICE" ? (
              <select className="form-select form-select-sm" aria-label="Filter value" value={draftValue} onChange={(event) => setDraftValue(event.target.value)}>
                <option value="">Choose</option>
                {draft.choices.map((choice) => <option key={choice} value={choice}>{choice}</option>)}
              </select>
            ) : draft?.type === "BOOLEAN" ? (
              <select className="form-select form-select-sm" aria-label="Filter value" value={draftValue} onChange={(event) => setDraftValue(event.target.value)}>
                <option value="">Choose</option>
                <option value="true">true</option>
                <option value="false">false</option>
              </select>
            ) : (
              <input
                className="form-control form-control-sm"
                aria-label="Filter value"
                type={draft?.type === "DATE" ? "date" : draft?.type === "NUMBER" ? "number" : "text"}
                value={draftValue}
                onChange={(event) => setDraftValue(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === "Enter") {
                    addCondition();
                  }
                }}
              />
            )
          ) : <span />}
          <button className="btn btn-accent btn-sm" type="button" onClick={addCondition}>Run filter</button>
          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setConditions([])}>Clear all</button>
          <input
            className="form-control form-control-sm"
            aria-label="Filter name"
            placeholder="Filter name"
            value={filterName}
            onChange={(event) => setFilterName(event.target.value)}
          />
          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={remember}>
            {renamingId ? "Rename filter" : "Save filter"}
          </button>
          {renamingId ? (
            <button
              className="btn btn-outline-secondary btn-sm"
              type="button"
              onClick={() => {
                setRenamingId(null);
                setFilterName("");
              }}
            >
              Cancel rename
            </button>
          ) : null}
        </div>
      ) : null}
      {saved.length > 0 ? (
        <div className="sn-breadcrumb" aria-label="Saved filters">
          {saved.map((filter) => (
            <span className="sn-crumb-group" key={filter.id}>
              <button className="sn-crumb" type="button" onClick={() => applySaved(filter)}>{filter.name}</button>
              <button className="sn-crumb" type="button" onClick={() => beginRename(filter)}>Rename</button>
              <button className="sn-crumb" type="button" aria-label={`Remove ${filter.name}`} onClick={() => removeSaved(filter)}>Remove</button>
            </span>
          ))}
        </div>
      ) : null}
      <div className="sn-breadcrumb" aria-label="Active filters">
        <button className="sn-crumb" type="button" onClick={() => setConditions([])}>All</button>
        {conditions.map((condition) => (
          <span className="sn-crumb-group" key={condition.id}>
            <span className="sn-crumb-sep">&gt;</span>
            <span className="sn-crumb sn-crumb-filter">
              {describe(condition, fields)}
              <button type="button" aria-label={`Remove ${describe(condition, fields)}`} onClick={() => setConditions((existing) => existing.filter((item) => item.id !== condition.id))}>×</button>
            </span>
          </span>
        ))}
        {selected.size > 0 ? <span className="sn-selected">{selected.size} selected</span> : null}
      </div>
      {message ? <div className="alert alert-warning sn-list-message">{message}</div> : null}
      {extra}
      {records.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">No records</h2>
          <p className="mb-0 text-secondary">Use New to save the first record.</p>
        </section>
      ) : (
        <div className="record-table sn-list-table">
          <table className="table mb-0">
            <thead>
              <tr>
                <th className="sn-check"><input type="checkbox" aria-label="Select all rows on this page" checked={allOnPage} onChange={togglePage} /></th>
                {columns.map((field) => (
                  <th key={field.name} aria-sort={sort.field === field.name ? (sort.direction === "ASC" ? "ascending" : "descending") : "none"}>
                    <button className="sn-sort" type="button" disabled={field.type === "JOURNAL"} onClick={() => toggleSort(field)}>
                      {field.label}
                      {sort.field === field.name ? <span className="sn-sort-mark">{sort.direction === "ASC" ? "▲" : "▼"}</span> : null}
                    </button>
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 ? (
                <tr><td colSpan={columns.length + 1} className="text-secondary sn-none">No records match the filter</td></tr>
              ) : null}
              {rows.map((record) => (
                <tr key={record.id} className={selected.has(record.id) ? "is-selected" : undefined}>
                  <td className="sn-check"><input type="checkbox" aria-label="Select row" checked={selected.has(record.id)} onChange={() => toggleRow(record.id)} /></td>
                  {columns.map((field, index) => (
                    <td key={field.name}>
                      {index === 0 ? (
                        <a
                          className="sn-row-link"
                          href={`#${record.id}`}
                          onClick={(event) => {
                            event.preventDefault();
                            onOpen(record);
                          }}
                        >
                          {cell(field, record) || "(empty)"}
                        </a>
                      ) : cell(field, record)}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {records.length > 0 ? (
        <div className="sn-pager">
          <span>{rangeStart} to {rangeEnd} of {visible.length}</span>
          <div className="sn-pager-buttons">
            <button type="button" aria-label="First page" disabled={current === 0} onClick={() => setPage(0)}>«</button>
            <button type="button" aria-label="Previous page" disabled={current === 0} onClick={() => setPage(current - 1)}>‹</button>
            <span>Page {current + 1} of {pages}</span>
            <button type="button" aria-label="Next page" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>›</button>
            <button type="button" aria-label="Last page" disabled={current >= pages - 1} onClick={() => setPage(pages - 1)}>»</button>
          </div>
          <label className="sn-page-size">
            Rows per page
            <select className="form-select form-select-sm" value={pageSize} onChange={(event) => setPageSize(Number(event.target.value))}>
              {pageSizes.map((size) => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
        </div>
      ) : null}
    </section>
  );
}
