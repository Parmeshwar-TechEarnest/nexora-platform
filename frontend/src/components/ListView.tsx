import { useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import {
  addRecordTag,
  deleteListFilter,
  fetchAssignees,
  fetchPersonalListLayout,
  fetchRecordTagMap,
  fetchSavedFilters,
  removeRecordTag,
  renameListFilter,
  resetPersonalListLayout,
  runBulkListAction,
  saveListFilter,
  savePersonalListLayout,
} from "../api";
import type { Assignee, DataRecord, FieldDefinition, RecordTag, SavedFilter } from "../api";
import { useAuth } from "../auth";
import { describe, filterRecords, needsValue, operatorsFor, sortRecords, toCsv } from "../listQuery";
import type { CellText, Condition, Operator, SortState } from "../listQuery";
import { ModuleListShell } from "./ModuleListShell";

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
  onRecordsChange?: (records: DataRecord[]) => void;
  tools?: ReactNode;
  extra?: ReactNode;
  onCustomizeList?: () => void;
};

const pageSizes = [10, 20, 50, 100];

export function ListView({
  tableId,
  title,
  fields,
  columns,
  records,
  cell,
  initialSort,
  canDelete,
  onNew,
  onOpen,
  onDelete,
  onRecordsChange,
  tools,
  extra,
  onCustomizeList,
}: Props) {
  const { user } = useAuth();
  const meUserId = user?.id ?? null;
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
  const [draftOr, setDraftOr] = useState(false);
  const [nextId, setNextId] = useState(1);
  const [message, setMessage] = useState<string | null>(null);
  const [saved, setSaved] = useState<SavedFilter[]>([]);
  const [filterName, setFilterName] = useState("");
  const [shareFilter, setShareFilter] = useState(false);
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [activeSavedId, setActiveSavedId] = useState<string | null>(null);
  const [tagCatalog, setTagCatalog] = useState<RecordTag[]>([]);
  const [tagsByRecord, setTagsByRecord] = useState<Record<string, RecordTag[]>>({});
  const [tagFilterId, setTagFilterId] = useState("");
  const [tagDraftByRecord, setTagDraftByRecord] = useState<Record<string, string>>({});
  const [tagBusyId, setTagBusyId] = useState<string | null>(null);
  const [personalized, setPersonalized] = useState(false);
  const [columnNames, setColumnNames] = useState<string[]>([]);
  const [widths, setWidths] = useState<Record<string, number>>({});
  const [columnOpen, setColumnOpen] = useState(false);
  const [draftColumns, setDraftColumns] = useState<string[]>([]);
  const [draftWidths, setDraftWidths] = useState<Record<string, number>>({});
  const [columnBusy, setColumnBusy] = useState(false);
  const [actionPanel, setActionPanel] = useState<"assign" | "tag" | null>(null);
  const [assignees, setAssignees] = useState<Assignee[]>([]);
  const [assignTo, setAssignTo] = useState("");
  const [bulkTagName, setBulkTagName] = useState("");
  const [actionBusy, setActionBusy] = useState(false);

  const canAssign = fields.some((field) => field.name === "assigned_to" && field.type === "REFERENCE");

  function reloadTags() {
    fetchRecordTagMap(tableId)
      .then((map) => {
        setTagCatalog(map.tags);
        setTagsByRecord(map.byRecord ?? {});
      })
      .catch(() => {
        setTagCatalog([]);
        setTagsByRecord({});
      });
  }

  function applyPersonalLayout(columnsFromServer: string[], widthsFromServer: Record<string, number>, isPersonalized: boolean) {
    const known = new Set(fields.map((field) => field.name));
    const cleaned = columnsFromServer.filter((name) => known.has(name));
    setPersonalized(isPersonalized && cleaned.length > 0);
    setColumnNames(cleaned);
    const nextWidths: Record<string, number> = {};
    for (const [name, width] of Object.entries(widthsFromServer ?? {})) {
      if (cleaned.includes(name) && typeof width === "number") {
        nextWidths[name] = width;
      }
    }
    setWidths(nextWidths);
  }

  useEffect(() => {
    setSort(initialSort);
  }, [initialSort.field, initialSort.direction]);

  const fieldKey = fields.map((field) => field.name).join("|");

  useEffect(() => {
    fetchSavedFilters(tableId).then(setSaved).catch(() => setSaved([]));
    reloadTags();
    setTagFilterId("");
    setColumnOpen(false);
    fetchPersonalListLayout(tableId)
      .then((layout) => applyPersonalLayout(layout.columns ?? [], layout.widths ?? {}, layout.personalized))
      .catch(() => applyPersonalLayout([], {}, false));
  }, [tableId, fieldKey]);

  const draft = filterable.find((field) => field.name === draftField);
  const operators = draft ? operatorsFor(draft) : [];

  const displayColumns = useMemo(() => {
    if (personalized && columnNames.length > 0) {
      return columnNames
        .map((name) => fields.find((field) => field.name === name))
        .filter((field): field is FieldDefinition => Boolean(field));
    }
    return columns;
  }, [personalized, columnNames, fields, columns]);

  const visible = useMemo(() => {
    let filtered = filterRecords(records, fields, conditions, search, displayColumns, cell, meUserId);
    if (tagFilterId) {
      filtered = filtered.filter((record) => (tagsByRecord[record.id] ?? []).some((tag) => tag.id === tagFilterId));
    }
    return sortRecords(filtered, fields, sort, cell);
  }, [records, fields, conditions, search, displayColumns, cell, sort, meUserId, tagFilterId, tagsByRecord]);

  const actionTargets = useMemo(() => {
    if (selected.size > 0) {
      return visible.filter((record) => selected.has(record.id));
    }
    return visible;
  }, [selected, visible]);

  const personalFilters = useMemo(() => saved.filter((filter) => !filter.shared), [saved]);
  const sharedFilters = useMemo(() => saved.filter((filter) => filter.shared), [saved]);

  const pages = Math.max(1, Math.ceil(visible.length / pageSize));
  const current = Math.min(page, pages - 1);
  const start = current * pageSize;
  const rows = visible.slice(start, start + pageSize);
  const allOnPage = rows.length > 0 && rows.every((record) => selected.has(record.id));

  useEffect(() => {
    setPage(0);
  }, [conditions, search, sort, pageSize, tagFilterId]);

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
    setActiveSavedId(null);
    setConditions((existing) => [
      ...existing,
      {
        id: nextId,
        field: draft.name,
        operator: draftOperator,
        value: needsValue(draftOperator) ? draftValue.trim() : "",
        or: existing.length > 0 && draftOr,
      },
    ]);
    setNextId((value) => value + 1);
    setDraftValue("");
    setDraftOr(false);
  }

  function removeCondition(id: number) {
    setConditions((existing) => {
      const next = existing.filter((item) => item.id !== id);
      return next.map((item, index) => (index === 0 ? { ...item, or: false } : item));
    });
    setActiveSavedId(null);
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
          setSaved((current) => current.map((item) => (item.id === updated.id ? updated : item)));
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
      shared: shareFilter,
      conditions: conditions.map((condition, index) => ({
        field: condition.field,
        operator: condition.operator,
        value: condition.value,
        or: index > 0 && Boolean(condition.or),
      })),
    })
      .then((created) => {
        setSaved((current) => [...current.filter((item) => item.id !== created.id), created]);
        setActiveSavedId(created.id);
        setFilterName("");
        setShareFilter(false);
      })
      .catch((caught: unknown) => setMessage(caught instanceof Error ? caught.message : "Unable to save the filter"));
  }

  function applySaved(filter: SavedFilter) {
    setConditions(filter.conditions.map((condition, index) => ({
      id: nextId + index,
      field: condition.field,
      operator: condition.operator as Operator,
      value: condition.value,
      or: index > 0 && Boolean(condition.or),
    })));
    setNextId((value) => value + filter.conditions.length);
    setActiveSavedId(filter.id);
    setMessage(null);
  }

  function beginRename(filter: SavedFilter) {
    if (!filter.canManage) {
      return;
    }
    setRenamingId(filter.id);
    setFilterName(filter.name);
    setShareFilter(filter.shared);
    setFilterOpen(true);
    setMessage(null);
  }

  function removeSaved(filter: SavedFilter) {
    if (!filter.canManage) {
      return;
    }
    if (!window.confirm(`Remove the filter ${filter.name}?`)) {
      return;
    }
    setMessage(null);
    void deleteListFilter(tableId, filter.id)
      .then(() => {
        setSaved((current) => current.filter((item) => item.id !== filter.id));
        if (activeSavedId === filter.id) {
          setActiveSavedId(null);
        }
        if (renamingId === filter.id) {
          setRenamingId(null);
          setFilterName("");
        }
      })
      .catch((caught: unknown) => setMessage(caught instanceof Error ? caught.message : "Unable to remove the filter"));
  }

  function renderSavedGroup(label: string, filters: SavedFilter[]) {
    if (filters.length === 0) {
      return null;
    }
    return (
      <div className="module-saved-filters" data-filter-group={label.toLowerCase()}>
        <h4>{label}</h4>
        {filters.map((filter) => (
          <div className={`module-saved-filter ${activeSavedId === filter.id ? "is-active" : ""}`} key={filter.id}>
            <button type="button" className="btn btn-link btn-sm p-0" onClick={() => applySaved(filter)}>{filter.name}</button>
            {filter.canManage ? (
              <>
                <button type="button" className="btn btn-link btn-sm p-0" onClick={() => beginRename(filter)}>Rename</button>
                <button type="button" className="btn btn-link btn-sm p-0" onClick={() => removeSaved(filter)}>Remove</button>
              </>
            ) : (
              <span className="module-saved-meta">Shared</span>
            )}
          </div>
        ))}
      </div>
    );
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

  function exportRows(mode: "filtered" | "selected" = "filtered") {
    const source = mode === "selected"
      ? visible.filter((record) => selected.has(record.id))
      : visible;
    if (source.length === 0) {
      setMessage(mode === "selected" ? "Select rows to export" : "No matching rows to export");
      return;
    }
    const blob = new Blob([toCsv(source, displayColumns, cell)], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `${title.toLowerCase().replace(/[^a-z0-9]+/g, "-")}.csv`;
    link.click();
    URL.revokeObjectURL(url);
    setMessage(`Exported ${source.length} ${source.length === 1 ? "row" : "rows"} to CSV`);
  }

  function openAssignPanel() {
    setActionPanel("assign");
    setColumnOpen(false);
    setFilterOpen(false);
    if (assignees.length === 0) {
      fetchAssignees().then(setAssignees).catch(() => setAssignees([]));
    }
  }

  function openBulkTagPanel() {
    setActionPanel("tag");
    setColumnOpen(false);
    setFilterOpen(false);
  }

  async function runBulkAssign() {
    if (actionTargets.length === 0) {
      setMessage("Select rows or apply a filter first");
      return;
    }
    setActionBusy(true);
    setMessage(null);
    try {
      const result = await runBulkListAction(tableId, {
        action: "ASSIGN",
        recordIds: actionTargets.map((record) => record.id),
        assignedTo: assignTo,
      });
      if (result.records.length > 0) {
        onRecordsChange?.(result.records);
      }
      setActionPanel(null);
      setMessage(
        result.failed > 0
          ? `Assigned ${result.updated}; ${result.failed} failed`
          : `Assigned ${result.updated} ${result.updated === 1 ? "record" : "records"}`,
      );
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to assign the records");
    } finally {
      setActionBusy(false);
    }
  }

  async function runBulkTag() {
    const name = bulkTagName.trim();
    if (name === "") {
      setMessage("Enter a tag name");
      return;
    }
    if (actionTargets.length === 0) {
      setMessage("Select rows or apply a filter first");
      return;
    }
    setActionBusy(true);
    setMessage(null);
    try {
      const result = await runBulkListAction(tableId, {
        action: "TAG",
        recordIds: actionTargets.map((record) => record.id),
        tagName: name,
      });
      reloadTags();
      setBulkTagName("");
      setActionPanel(null);
      setMessage(
        result.failed > 0
          ? `Tagged ${result.updated}; ${result.failed} failed`
          : `Tagged ${result.updated} ${result.updated === 1 ? "record" : "records"}`,
      );
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to tag the records");
    } finally {
      setActionBusy(false);
    }
  }

  async function applyTag(recordId: string) {
    const name = (tagDraftByRecord[recordId] ?? "").trim();
    if (name === "") {
      setMessage("Enter a tag name");
      return;
    }
    setTagBusyId(recordId);
    setMessage(null);
    try {
      await addRecordTag(tableId, recordId, name);
      setTagDraftByRecord((current) => ({ ...current, [recordId]: "" }));
      reloadTags();
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to add the tag");
    } finally {
      setTagBusyId(null);
    }
  }

  async function dropTag(recordId: string, tagId: string) {
    setTagBusyId(recordId);
    setMessage(null);
    try {
      await removeRecordTag(tableId, recordId, tagId);
      reloadTags();
      if (tagFilterId === tagId) {
        // Keep filter; empty results are fine until user clears it.
      }
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to remove the tag");
    } finally {
      setTagBusyId(null);
    }
  }

  function openColumnEditor() {
    const current = displayColumns.map((field) => field.name);
    setDraftColumns(current.length > 0 ? current : columns.map((field) => field.name));
    setDraftWidths({ ...widths });
    setColumnOpen(true);
    setFilterOpen(false);
  }

  function toggleDraftColumn(name: string) {
    setDraftColumns((current) => {
      if (current.includes(name)) {
        return current.filter((item) => item !== name);
      }
      return [...current, name];
    });
  }

  function moveDraftColumn(name: string, delta: number) {
    setDraftColumns((current) => {
      const index = current.indexOf(name);
      if (index < 0) {
        return current;
      }
      const next = index + delta;
      if (next < 0 || next >= current.length) {
        return current;
      }
      const copy = [...current];
      const [item] = copy.splice(index, 1);
      copy.splice(next, 0, item);
      return copy;
    });
  }

  async function persistColumns() {
    if (draftColumns.length === 0) {
      setMessage("Choose at least one column");
      return;
    }
    setColumnBusy(true);
    setMessage(null);
    try {
      const cleanedWidths: Record<string, number> = {};
      for (const name of draftColumns) {
        const width = draftWidths[name];
        if (typeof width === "number" && width >= 60 && width <= 800) {
          cleanedWidths[name] = width;
        }
      }
      const savedLayout = await savePersonalListLayout(tableId, { columns: draftColumns, widths: cleanedWidths });
      applyPersonalLayout(savedLayout.columns, savedLayout.widths ?? {}, true);
      setColumnOpen(false);
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to save column layout");
    } finally {
      setColumnBusy(false);
    }
  }

  async function clearPersonalColumns() {
    setColumnBusy(true);
    setMessage(null);
    try {
      await resetPersonalListLayout(tableId);
      applyPersonalLayout([], {}, false);
      setColumnOpen(false);
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to reset column layout");
    } finally {
      setColumnBusy(false);
    }
  }

  async function runAction(action: string) {
    setMessage(null);
    if (action === "export-filtered") {
      exportRows("filtered");
      return;
    }
    if (action === "export-selected") {
      exportRows("selected");
      return;
    }
    if (action === "assign") {
      if (!canAssign) {
        setMessage("This table has no assigned_to field");
        return;
      }
      openAssignPanel();
      return;
    }
    if (action === "tag") {
      openBulkTagPanel();
      return;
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

  const columnPanel = columnOpen ? (
    <div className="module-column-panel" data-list-column-editor="true">
      <h3>Personal columns</h3>
      <p className="module-filter-hint">Show, hide, reorder, and set widths. Layout is saved for you on this table.</p>
      <ul className="module-column-list">
        {fields.map((field) => {
          const checked = draftColumns.includes(field.name);
          const order = draftColumns.indexOf(field.name);
          return (
            <li key={field.name} className={checked ? "is-on" : undefined}>
              <label>
                <input type="checkbox" checked={checked} onChange={() => toggleDraftColumn(field.name)} />
                <span>{field.label}</span>
              </label>
              {checked ? (
                <span className="module-column-controls">
                  <button className="btn btn-outline-secondary btn-sm" type="button" aria-label={`Move ${field.label} up`} disabled={order <= 0} onClick={() => moveDraftColumn(field.name, -1)}>↑</button>
                  <button className="btn btn-outline-secondary btn-sm" type="button" aria-label={`Move ${field.label} down`} disabled={order < 0 || order >= draftColumns.length - 1} onClick={() => moveDraftColumn(field.name, 1)}>↓</button>
                  <input
                    className="form-control form-control-sm module-column-width"
                    type="number"
                    min={60}
                    max={800}
                    aria-label={`${field.label} width`}
                    placeholder="Width"
                    value={draftWidths[field.name] ?? ""}
                    onChange={(event) => {
                      const raw = event.target.value;
                      setDraftWidths((current) => {
                        const next = { ...current };
                        if (raw === "") {
                          delete next[field.name];
                        } else {
                          next[field.name] = Number(raw);
                        }
                        return next;
                      });
                    }}
                  />
                </span>
              ) : null}
            </li>
          );
        })}
      </ul>
      <div className="module-filter-actions">
        <button className="btn btn-accent btn-sm" type="button" disabled={columnBusy} onClick={() => void persistColumns()}>Save columns</button>
        <button className="btn btn-outline-secondary btn-sm" type="button" disabled={columnBusy || !personalized} onClick={() => void clearPersonalColumns()}>Reset to default</button>
        <button className="btn btn-outline-secondary btn-sm" type="button" disabled={columnBusy} onClick={() => setColumnOpen(false)}>Close</button>
      </div>
    </div>
  ) : null;

  const filterPanel = (
    <div className="module-filter-stack" data-list-filter-builder="true">
      <h3>Condition builder</h3>
      <p className="module-filter-hint">AND starts a new group; OR joins within a group — same as report filters. Save personal or shared to reopen later.</p>
      <div className="module-filter-row">
        <select
          className="form-select form-select-sm"
          aria-label="Join with previous"
          data-filter-junction="true"
          value={conditions.length === 0 ? "and" : (draftOr ? "or" : "and")}
          disabled={conditions.length === 0}
          onChange={(event) => setDraftOr(event.target.value === "or")}
        >
          <option value="and">AND</option>
          <option value="or">OR</option>
        </select>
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
          ) : draft?.type === "REFERENCE" && draft.referenceTarget === "PERSON" ? (
            <select className="form-select form-select-sm" aria-label="Filter value" value={draftValue} onChange={(event) => setDraftValue(event.target.value)}>
              <option value="">Choose</option>
              <option value="__me__">Me</option>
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
      </div>
      <div className="module-filter-actions">
        <button className="btn btn-accent btn-sm" type="button" onClick={addCondition}>Add condition</button>
        <button
          className="btn btn-outline-secondary btn-sm"
          type="button"
          onClick={() => {
            setConditions([]);
            setDraftOr(false);
            setActiveSavedId(null);
          }}
        >
          Clear all
        </button>
      </div>
      <div className="module-filter-save">
        <input
          className="form-control form-control-sm"
          aria-label="Filter name"
          placeholder="e.g. My open incidents"
          value={filterName}
          onChange={(event) => setFilterName(event.target.value)}
        />
        {!renamingId ? (
          <label className="module-filter-share">
            <input type="checkbox" checked={shareFilter} onChange={(event) => setShareFilter(event.target.checked)} />
            Shared
          </label>
        ) : null}
        <button className="btn btn-outline-secondary btn-sm" type="button" onClick={remember}>
          {renamingId ? "Rename" : "Save filter"}
        </button>
        {renamingId ? (
          <button
            className="btn btn-outline-secondary btn-sm"
            type="button"
            onClick={() => {
              setRenamingId(null);
              setFilterName("");
              setShareFilter(false);
            }}
          >
            Cancel
          </button>
        ) : null}
      </div>
      {renderSavedGroup("Personal", personalFilters)}
      {renderSavedGroup("Shared", sharedFilters)}
    </div>
  );

  return (
    <div className="module-list-page">
      <ModuleListShell
        title={title}
        subtitle={`${records.length} total · ${visible.length} matching`}
        activeFilterCount={conditions.length}
        filterOpen={filterOpen}
        filterPanel={filterPanel}
        toolbarLeft={(
          <>
            <input
              className="form-control form-control-sm module-toolbar-search"
              placeholder={`Search ${title.toLowerCase()}…`}
              aria-label={`Search ${title}`}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
            <button
              className={`btn btn-outline-secondary btn-sm ${filterOpen || conditions.length > 0 ? "is-filter-active" : ""}`}
              type="button"
              aria-expanded={filterOpen}
              onClick={() => {
                setFilterOpen((open) => !open);
                setColumnOpen(false);
              }}
            >
              Filter{conditions.length > 0 ? ` (${conditions.length})` : ""}
            </button>
            <button
              className={`btn btn-outline-secondary btn-sm ${columnOpen || personalized ? "is-filter-active" : ""}`}
              type="button"
              aria-expanded={columnOpen}
              data-column-personalize="true"
              onClick={() => {
                if (columnOpen) {
                  setColumnOpen(false);
                } else {
                  openColumnEditor();
                }
              }}
            >
              Columns{personalized ? " ★" : ""}
            </button>
            <select
              className="form-select form-select-sm module-toolbar-actions"
              aria-label="Filter by tag"
              value={tagFilterId}
              onChange={(event) => setTagFilterId(event.target.value)}
              data-tag-filter="true"
            >
              <option value="">All tags</option>
              {tagCatalog.map((tag) => (
                <option key={tag.id} value={tag.id}>
                  {tag.name}{typeof tag.usageCount === "number" ? ` (${tag.usageCount})` : ""}
                </option>
              ))}
            </select>
            <select
              className="form-select form-select-sm module-toolbar-actions"
              aria-label="List actions"
              data-list-actions="true"
              value=""
              onChange={(event) => void runAction(event.target.value)}
            >
              <option value="">Actions…</option>
              <option value="export-filtered">Export filtered CSV ({visible.length})</option>
              <option value="export-selected" disabled={selected.size === 0}>Export selected CSV</option>
              {canAssign ? <option value="assign">Assign… ({actionTargets.length})</option> : null}
              <option value="tag">Add tag… ({actionTargets.length})</option>
              {canDelete ? <option value="delete" disabled={selected.size === 0}>Delete selected</option> : null}
            </select>
            {tools}
            {onCustomizeList ? (
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={onCustomizeList}>
                Customize list
              </button>
            ) : null}
          </>
        )}
        toolbarRight={(
          <button className="btn btn-accent btn-sm module-list-primary-action" type="button" onClick={onNew}>
            + New
          </button>
        )}
        footerLeft={(
          <span>
            {rangeStart}–{rangeEnd} of {visible.length}
            {selected.size > 0 ? ` · ${selected.size} selected` : ""}
          </span>
        )}
        footerRight={(
          <>
            <div className="module-pager-buttons">
              <button type="button" aria-label="First page" disabled={current === 0} onClick={() => setPage(0)}>«</button>
              <button type="button" aria-label="Previous page" disabled={current === 0} onClick={() => setPage(current - 1)}>‹</button>
              <span>Page {current + 1} / {pages}</span>
              <button type="button" aria-label="Next page" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>›</button>
              <button type="button" aria-label="Last page" disabled={current >= pages - 1} onClick={() => setPage(pages - 1)}>»</button>
            </div>
            <label className="module-page-size">
              Rows
              <select className="form-select form-select-sm" value={pageSize} onChange={(event) => setPageSize(Number(event.target.value))}>
                {pageSizes.map((size) => <option key={size} value={size}>{size}</option>)}
              </select>
            </label>
          </>
        )}
      >
        {conditions.length > 0 ? (
          <div className="module-filter-breadcrumb" aria-label="Active filters" data-filter-breadcrumb="true">
            <button
              className="sn-crumb"
              type="button"
              onClick={() => {
                setConditions([]);
                setDraftOr(false);
                setActiveSavedId(null);
              }}
            >
              All
            </button>
            {conditions.map((condition, index) => (
              <span className="sn-crumb-group" key={condition.id}>
                <span className={`sn-crumb-sep ${index > 0 && condition.or ? "is-or" : "is-and"}`} data-junction={index === 0 ? "start" : condition.or ? "or" : "and"}>
                  {index === 0 ? ">" : condition.or ? "OR" : "AND"}
                </span>
                <span className="sn-crumb sn-crumb-filter">
                  {describe(condition, fields)}
                  <button type="button" aria-label={`Remove ${describe(condition, fields)}`} onClick={() => removeCondition(condition.id)}>×</button>
                </span>
              </span>
            ))}
          </div>
        ) : null}
        {message ? <div className="alert alert-warning sn-list-message">{message}</div> : null}
        {actionPanel === "assign" ? (
          <div className="module-bulk-panel" data-list-bulk-assign="true">
            <h3>Bulk assign</h3>
            <p className="module-filter-hint">
              {selected.size > 0
                ? `Assign ${actionTargets.length} selected ${actionTargets.length === 1 ? "row" : "rows"}.`
                : `Assign all ${actionTargets.length} filtered ${actionTargets.length === 1 ? "row" : "rows"}.`}
            </p>
            <div className="module-filter-row">
              <select
                className="form-select form-select-sm"
                aria-label="Assignee"
                value={assignTo}
                onChange={(event) => setAssignTo(event.target.value)}
              >
                <option value="">Unassigned</option>
                {assignees.map((person) => (
                  <option key={person.id} value={person.id}>{person.displayName}</option>
                ))}
              </select>
              <button className="btn btn-accent btn-sm" type="button" disabled={actionBusy || actionTargets.length === 0} onClick={() => void runBulkAssign()}>
                Assign
              </button>
              <button className="btn btn-outline-secondary btn-sm" type="button" disabled={actionBusy} onClick={() => setActionPanel(null)}>Cancel</button>
            </div>
          </div>
        ) : null}
        {actionPanel === "tag" ? (
          <div className="module-bulk-panel" data-list-bulk-tag="true">
            <h3>Bulk add tag</h3>
            <p className="module-filter-hint">
              {selected.size > 0
                ? `Tag ${actionTargets.length} selected ${actionTargets.length === 1 ? "row" : "rows"}.`
                : `Tag all ${actionTargets.length} filtered ${actionTargets.length === 1 ? "row" : "rows"}.`}
            </p>
            <div className="module-filter-row">
              <input
                className="form-control form-control-sm"
                aria-label="Bulk tag name"
                placeholder="Tag name"
                value={bulkTagName}
                onChange={(event) => setBulkTagName(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === "Enter") {
                    event.preventDefault();
                    void runBulkTag();
                  }
                }}
              />
              <button className="btn btn-accent btn-sm" type="button" disabled={actionBusy || actionTargets.length === 0} onClick={() => void runBulkTag()}>
                Tag
              </button>
              <button className="btn btn-outline-secondary btn-sm" type="button" disabled={actionBusy} onClick={() => setActionPanel(null)}>Cancel</button>
            </div>
          </div>
        ) : null}
        {columnPanel}
        {extra}
        {records.length === 0 ? (
          <div className="module-empty">
            <h2>No records yet</h2>
            <p>Use <strong>New</strong> to create the first {title.toLowerCase()}.</p>
            <button className="btn btn-accent btn-sm" type="button" onClick={onNew}>+ New</button>
          </div>
        ) : (
          <div className="module-list-table-wrap">
            <table className="module-list-table">
              <thead>
                <tr>
                  <th className="sn-check"><input type="checkbox" aria-label="Select all rows on this page" checked={allOnPage} onChange={togglePage} /></th>
                  {displayColumns.map((field) => (
                    <th
                      key={field.name}
                      style={widths[field.name] ? { width: widths[field.name], minWidth: widths[field.name] } : undefined}
                      aria-sort={sort.field === field.name ? (sort.direction === "ASC" ? "ascending" : "descending") : "none"}
                    >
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
                  <tr><td colSpan={displayColumns.length + 1} className="text-secondary sn-none">No records match the filter</td></tr>
                ) : null}
                {rows.map((record) => (
                  <tr key={record.id} className={selected.has(record.id) ? "is-selected" : undefined}>
                    <td className="sn-check"><input type="checkbox" aria-label="Select row" checked={selected.has(record.id)} onChange={() => toggleRow(record.id)} /></td>
                    {displayColumns.map((field, index) => (
                      <td key={field.name} style={widths[field.name] ? { width: widths[field.name], minWidth: widths[field.name] } : undefined}>
                        {index === 0 ? (
                          <div className="module-record-cell">
                            <a
                              className="record-name"
                              href={`#${record.id}`}
                              onClick={(event) => {
                                event.preventDefault();
                                onOpen(record);
                              }}
                            >
                              {cell(field, record) || "(empty)"}
                            </a>
                            <div className="module-tag-row" data-record-tags={record.id}>
                              {(tagsByRecord[record.id] ?? []).map((tag) => (
                                <span className="module-tag" key={tag.id}>
                                  {tag.name}
                                  <button
                                    type="button"
                                    aria-label={`Remove tag ${tag.name}`}
                                    disabled={tagBusyId === record.id}
                                    onClick={() => void dropTag(record.id, tag.id)}
                                  >
                                    ×
                                  </button>
                                </span>
                              ))}
                              <span className="module-tag-add">
                                <input
                                  className="form-control form-control-sm"
                                  placeholder="Add tag"
                                  aria-label={`Add tag to ${cell(field, record) || "record"}`}
                                  value={tagDraftByRecord[record.id] ?? ""}
                                  disabled={tagBusyId === record.id}
                                  onChange={(event) => setTagDraftByRecord((current) => ({ ...current, [record.id]: event.target.value }))}
                                  onKeyDown={(event) => {
                                    if (event.key === "Enter") {
                                      event.preventDefault();
                                      void applyTag(record.id);
                                    }
                                  }}
                                />
                                <button
                                  className="btn btn-outline-secondary btn-sm"
                                  type="button"
                                  disabled={tagBusyId === record.id}
                                  onClick={() => void applyTag(record.id)}
                                >
                                  Tag
                                </button>
                              </span>
                            </div>
                          </div>
                        ) : cell(field, record)}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </ModuleListShell>
    </div>
  );
}
