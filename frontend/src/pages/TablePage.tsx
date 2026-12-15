import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { addFields, attachTaskKnowledge, createClientScript, createUiPolicy, deleteAttachment, deleteFormTemplate, deleteRecord, detachTaskKnowledge, fetchAssignees, fetchAttachments, fetchClientScripts, fetchClocks, fetchForm, fetchFormTemplates, fetchGroups, fetchHistory, fetchListLayout, fetchRecord, fetchRecords, fetchRelatedLists, fetchRelatedRecords, fetchTable, fetchTables, fetchTaskKnowledge, fetchUiPolicies, saveFormTemplate, saveRecord, searchKnowledge, uploadAttachment } from "../api";
import type { Assignee, AttachmentInfo, AuditEntry, ClientScript, ClientScriptWhen, DataRecord, DataTable, FieldDefinition, FieldType, FormLayout, FormTemplate, Group, JournalKind, KnowledgeSearchHit, ListLayout, RelatedListDefinition, RelatedRecords, SlaClock, TableSummary, TaskKnowledgeLink, UiPolicy, UiPolicyCondition } from "../api";
import { useAuth } from "../auth";
import { runOnChange, runOnLoad, runOnSubmit } from "../clientScripts";
import type { GFormApi } from "../clientScripts";
import { ActivityStream } from "../components/ActivityStream";
import { AppShell } from "../components/AppShell";
import { ListView } from "../components/ListView";
import { RecordFormSection, RecordFormShell } from "../components/RecordFormShell";
import { TableLayoutEditor } from "./TableLayoutEditor";
import { AccessRulesEditor } from "./AccessRulesEditor";
import { ImportRows } from "./ImportRows";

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

export function TablePage({ mode = "work" }: { mode?: "work" | "studio" }) {
  const { tableId = "" } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const { user } = useAuth();
  const designing = mode === "studio";
  const [activeTab, setActiveTab] = useState("");
  const [table, setTable] = useState<DataTable | null>(null);
  const [form, setForm] = useState<FormLayout | null>(null);
  const [listLayout, setListLayout] = useState<ListLayout | null>(null);
  const [relatedLists, setRelatedLists] = useState<RelatedListDefinition[]>([]);
  const [relatedRows, setRelatedRows] = useState<RelatedRecords[]>([]);
  const [records, setRecords] = useState<DataRecord[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [references, setReferences] = useState<Record<string, DataRecord[]>>({});
  const [assignees, setAssignees] = useState<Assignee[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [history, setHistory] = useState<AuditEntry[]>([]);
  const [attachments, setAttachments] = useState<AttachmentInfo[]>([]);
  const [taskKnowledge, setTaskKnowledge] = useState<TaskKnowledgeLink[]>([]);
  const [knowledgeQuery, setKnowledgeQuery] = useState("");
  const [knowledgeHits, setKnowledgeHits] = useState<KnowledgeSearchHit[]>([]);
  const [knowledgeBusy, setKnowledgeBusy] = useState(false);
  const [clocks, setClocks] = useState<SlaClock[]>([]);
  const [values, setValues] = useState<Record<string, string>>({});
  const [editingId, setEditingId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [layoutOpen, setLayoutOpen] = useState(false);
  const [formTemplates, setFormTemplates] = useState<FormTemplate[]>([]);
  const [templateName, setTemplateName] = useState("");
  const [templateBusy, setTemplateBusy] = useState(false);
  const [scriptUi, setScriptUi] = useState<Record<string, { display?: boolean; mandatory?: boolean; readOnly?: boolean }>>({});
  const [refresh, setRefresh] = useState(0);
  const [newLabel, setNewLabel] = useState("");
  const [newHelpText, setNewHelpText] = useState("");
  const [newType, setNewType] = useState<FieldType>("TEXT");
  const [newRequired, setNewRequired] = useState(false);
  const [newChoices, setNewChoices] = useState("");
  const [newReference, setNewReference] = useState("");
  const [newJournal, setNewJournal] = useState<JournalKind | "">("");
  const [policies, setPolicies] = useState<UiPolicy[]>([]);
  const [policyConditions, setPolicyConditions] = useState<Array<{ field: string; value: string }>>([{ field: "", value: "" }]);
  const [thenField, setThenField] = useState("");
  const [policyEffect, setPolicyEffect] = useState<"HIDE" | "REQUIRE" | "READ_ONLY">("REQUIRE");
  const [clientScripts, setClientScripts] = useState<ClientScript[]>([]);
  const [scriptName, setScriptName] = useState("");
  const [scriptWhen, setScriptWhen] = useState<ClientScriptWhen>("ON_CHANGE");
  const [scriptField, setScriptField] = useState("");
  const [scriptBody, setScriptBody] = useState("g_form.setValue('short_description', g_form.getValue(control) + ' (scripted)');");

  useEffect(() => {
    let active = true;
    setEditingId(null);
    setCreating(false);
    setError(null);
    setTable(null);
    Promise.all([
      fetchTable(tableId),
      fetchRecords(tableId),
      fetchForm(tableId),
      fetchListLayout(tableId),
      fetchRelatedLists(tableId),
      fetchUiPolicies(tableId),
      fetchClientScripts(tableId),
      fetchFormTemplates(tableId).catch(() => [] as FormTemplate[]),
    ])
      .then(([loadedTable, loadedRecords, loadedForm, loadedList, loadedRelated, loadedPolicies, loadedScripts, loadedTemplates]) => {
        if (!active) {
          return;
        }
        setTable(loadedTable);
        setRecords(loadedRecords);
        setForm(loadedForm);
        setListLayout(loadedList);
        setRelatedLists(loadedRelated);
        setPolicies(loadedPolicies);
        setClientScripts(loadedScripts);
        setFormTemplates(loadedTemplates);
        setTemplateName("");
        setValues(emptyValues(loadedTable));
      })
      .catch((caught: unknown) => {
        if (active) {
          setError(caught instanceof Error ? caught.message : "Unable to open the table");
        }
      });
    return () => {
      active = false;
    };
  }, [tableId]);

  useEffect(() => {
    if (!table) {
      return;
    }
    const ids = [...new Set(table.fields.map((field) => field.referenceTableId).filter((id): id is string => Boolean(id)))];
    Promise.all(ids.map(async (id) => [id, await fetchRecords(id)] as const))
      .then((pairs) => setReferences(Object.fromEntries(pairs)))
      .catch(() => setReferences({}));
  }, [table]);

  useEffect(() => {
    if (!table?.extendsTask) {
      return;
    }
    fetchAssignees().then(setAssignees).catch(() => setAssignees([]));
    fetchGroups().then(setGroups).catch(() => setGroups([]));
  }, [table]);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchTables().then(setTables).catch(() => setTables([]));
  }, [user]);

  useEffect(() => {
    if (!editingId) {
      setRelatedRows([]);
      setHistory([]);
      setAttachments([]);
      setTaskKnowledge([]);
      setKnowledgeHits([]);
      setKnowledgeQuery("");
      setClocks([]);
      return;
    }
    fetchRelatedRecords(tableId, editingId)
      .then(setRelatedRows)
      .catch(() => setRelatedRows([]));
    fetchHistory(tableId, editingId).then(setHistory).catch(() => setHistory([]));
    fetchAttachments(tableId, editingId).then(setAttachments).catch(() => setAttachments([]));
    fetchClocks(tableId, editingId).then(setClocks).catch(() => setClocks([]));
    if (table?.extendsTask) {
      fetchTaskKnowledge(tableId, editingId).then(setTaskKnowledge).catch(() => setTaskKnowledge([]));
    } else {
      setTaskKnowledge([]);
    }
  }, [editingId, tableId, relatedLists, refresh, table?.extendsTask]);

  useEffect(() => {
    const target = searchParams.get("open");
    if (!table || !target || table.id !== tableId) {
      return;
    }
    openRecord(target);
    setSearchParams({}, { replace: true });
  }, [table, searchParams]);

  function emptyValues(loaded: DataTable): Record<string, string> {
    return Object.fromEntries(loaded.fields.map((field) => [field.name, field.type === "BOOLEAN" ? "false" : ""]));
  }

  const sections = form?.sections ?? (table ? [{ name: "Details", fields: table.fields.map((field) => field.name), annotation: null }] : []);

  function isServerOwned(field: FieldDefinition): boolean {
    return Boolean(table?.extendsTask) && (field.name === "number" || field.name === "opened_at" || field.name === "closed_at");
  }

  function buildGForm(
    snapshot: Record<string, string>,
    apply: (next: Record<string, string>) => void,
    isNew: boolean,
  ): GFormApi {
    const bag = { ...snapshot };
    return {
      getValue(field: string) {
        return bag[field] ?? "";
      },
      setValue(field: string, value: string) {
        bag[field] = value == null ? "" : String(value);
        apply({ ...bag });
      },
      setDisplay(field: string, visible: boolean) {
        setScriptUi((current) => ({ ...current, [field]: { ...current[field], display: visible } }));
      },
      setMandatory(field: string, mandatory: boolean) {
        setScriptUi((current) => ({ ...current, [field]: { ...current[field], mandatory } }));
      },
      setReadOnly(field: string, readOnly: boolean) {
        setScriptUi((current) => ({ ...current, [field]: { ...current[field], readOnly } }));
      },
      addErrorMessage(text: string) {
        setError(text);
      },
      clearMessages() {
        setError(null);
      },
      isNewRecord() {
        return isNew;
      },
    };
  }

  function applyFieldChange(fieldName: string, nextValue: string) {
    const field = table?.fields.find((item) => item.name === fieldName);
    if ((field && isServerOwned(field)) || fieldReadOnly(fieldName)) {
      return;
    }
    setValues((current) => {
      const next = { ...current, [fieldName]: nextValue };
      const gForm = buildGForm(next, (updated) => {
        Object.assign(next, updated);
      }, creating && !editingId);
      const problem = runOnChange(clientScripts, fieldName, gForm);
      if (problem) {
        setError(problem);
      }
      return { ...next };
    });
  }

  function policyConditionsOf(policy: UiPolicy): UiPolicyCondition[] {
    if (policy.conditions && policy.conditions.length > 0) {
      return policy.conditions;
    }
    return [{ field: policy.whenField, operator: "is", value: policy.whenValue }];
  }

  function policyMatches(policy: UiPolicy): boolean {
    return policyConditionsOf(policy).every((condition) => (values[condition.field] ?? "").trim() === condition.value);
  }

  function matchingPolicies(name: string, effect: UiPolicy["effect"]): UiPolicy[] {
    return policies.filter((policy) => policyMatches(policy) && policy.thenField === name && policy.effect === effect);
  }

  function fieldHidden(name: string): boolean {
    if (matchingPolicies(name, "HIDE").length > 0) {
      return true;
    }
    return scriptUi[name]?.display === false;
  }

  function fieldForced(name: string): boolean {
    if (fieldHidden(name)) {
      return false;
    }
    const field = table?.fields.find((item) => item.name === name);
    return Boolean(field?.required)
      || matchingPolicies(name, "REQUIRE").length > 0
      || scriptUi[name]?.mandatory === true;
  }

  function fieldReadOnly(name: string): boolean {
    if (fieldHidden(name)) {
      return false;
    }
    const field = table?.fields.find((item) => item.name === name);
    if (field && isServerOwned(field)) {
      return true;
    }
    if (matchingPolicies(name, "READ_ONLY").length > 0) {
      return true;
    }
    return scriptUi[name]?.readOnly === true;
  }

  function readOnlyReason(field: FieldDefinition): string | null {
    if (!fieldReadOnly(field.name)) {
      return null;
    }
    if (isServerOwned(field)) {
      return "System-managed field";
    }
    const policy = matchingPolicies(field.name, "READ_ONLY")[0];
    if (policy) {
      const when = policyConditionsOf(policy)
        .map((condition) => {
          const label = table?.fields.find((item) => item.name === condition.field)?.label ?? condition.field;
          return `${label} is ${condition.value}`;
        })
        .join(" and ");
      return `Read-only by UI policy when ${when}`;
    }
    if (scriptUi[field.name]?.readOnly) {
      return "Read-only by client script";
    }
    return "Read-only";
  }

  function mandatoryReason(field: FieldDefinition): string | null {
    if (!fieldForced(field.name)) {
      return null;
    }
    if (field.required) {
      return "Required";
    }
    if (matchingPolicies(field.name, "REQUIRE").length > 0) {
      return "Required by UI policy";
    }
    if (scriptUi[field.name]?.mandatory) {
      return "Required by client script";
    }
    return "Required";
  }

  function validate(): string | null {
    if (!table) {
      return null;
    }
    for (let index = 0; index < sections.length; index += 1) {
      for (const name of sections[index].fields) {
        const field = table.fields.find((item) => item.name === name);
        if (!field || fieldHidden(field.name) || !fieldForced(field.name) || !showWorkNotes(field) || field.type === "BOOLEAN" || isServerOwned(field) || fieldReadOnly(field.name)) {
          continue;
        }
        if (field.type === "JOURNAL" && editingId) {
          continue;
        }
        if ((values[field.name] ?? "").trim() === "") {
          setActiveTab(`section:${index}`);
          return `${field.label} is required`;
        }
      }
    }
    return null;
  }

  function showRecord(loaded: DataRecord) {
    if (!table) {
      return;
    }
    setCreating(false);
    setEditingId(loaded.id);
    const next = emptyValues(table);
    for (const field of table.fields) {
      const stored = loaded.values[field.name] ?? "";
      if (field.type === "JOURNAL") {
        next[field.name] = "";
      } else if (field.type === "DATE_TIME") {
        next[field.name] = stored.slice(0, 16);
      } else {
        next[field.name] = stored;
      }
    }
    setScriptUi({});
    const gForm = buildGForm(next, (updated) => Object.assign(next, updated), false);
    const problem = runOnLoad(clientScripts, gForm);
    setValues({ ...next });
    setActiveTab("section:0");
    setError(problem);
  }

  function startCreate() {
    if (!table) {
      return;
    }
    const next = emptyValues(table);
    setCreating(true);
    setEditingId(null);
    setScriptUi({});
    const gForm = buildGForm(next, (updated) => Object.assign(next, updated), true);
    const problem = runOnLoad(clientScripts, gForm);
    setValues({ ...next });
    setActiveTab("section:0");
    setError(problem);
  }

  function applyFormTemplate(templateId: string) {
    if (!table || !templateId) {
      return;
    }
    const template = formTemplates.find((item) => item.id === templateId);
    if (!template) {
      return;
    }
    const next = { ...values };
    for (const field of table.fields) {
      if (field.type === "JOURNAL" || isServerOwned(field) || fieldHidden(field.name) || fieldReadOnly(field.name)) {
        continue;
      }
      const preset = template.values[field.name];
      if (preset != null && preset !== "") {
        next[field.name] = field.type === "DATE_TIME" ? preset.slice(0, 16) : preset;
      }
    }
    const gForm = buildGForm(next, (updated) => Object.assign(next, updated), creating && !editingId);
    const problem = runOnLoad(clientScripts, gForm);
    setValues({ ...next });
    setError(problem);
  }

  async function rememberFormTemplate() {
    if (!table) {
      return;
    }
    const name = templateName.trim();
    if (name === "") {
      setError("Template name is required");
      return;
    }
    const preset: Record<string, string> = {};
    for (const field of table.fields) {
      if (field.type === "JOURNAL" || field.name === "number" || field.name === "opened_by") {
        continue;
      }
      const value = (values[field.name] ?? "").trim();
      if (value !== "") {
        preset[field.name] = value;
      }
    }
    if (Object.keys(preset).length === 0) {
      setError("Fill at least one field before saving a template");
      return;
    }
    setTemplateBusy(true);
    setError(null);
    try {
      const created = await saveFormTemplate(table.id, { name, values: preset });
      setFormTemplates((current) => [...current.filter((item) => item.id !== created.id), created].sort((a, b) => a.name.localeCompare(b.name)));
      setTemplateName("");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the template");
    } finally {
      setTemplateBusy(false);
    }
  }

  async function removeFormTemplate(templateId: string) {
    if (!table) {
      return;
    }
    const template = formTemplates.find((item) => item.id === templateId);
    if (!template || !window.confirm(`Remove template ${template.name}?`)) {
      return;
    }
    setTemplateBusy(true);
    setError(null);
    try {
      await deleteFormTemplate(table.id, templateId);
      setFormTemplates((current) => current.filter((item) => item.id !== templateId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to remove the template");
    } finally {
      setTemplateBusy(false);
    }
  }

  function openRecord(recordId: string) {
    if (!table) {
      return;
    }
    void fetchRecord(table.id, recordId)
      .then((loaded) => {
        setRecords((current) => (current.some((record) => record.id === loaded.id)
          ? current.map((record) => (record.id === loaded.id ? loaded : record))
          : [loaded, ...current]));
        showRecord(loaded);
      })
      .catch((caught: unknown) => {
        setError(caught instanceof Error ? caught.message : "Unable to open the record");
      });
  }

  function closeForm() {
    if (!table) {
      return;
    }
    setCreating(false);
    setEditingId(null);
    setValues(emptyValues(table));
    setError(null);
  }

  async function save(mode: "close" | "stay" | "new") {
    if (!table) {
      return;
    }
    const problem = validate();
    if (problem) {
      setError(problem);
      return;
    }
    const working = { ...values };
    const gForm = buildGForm(working, (updated) => Object.assign(working, updated), creating && !editingId);
    const scriptProblem = runOnSubmit(clientScripts, gForm);
    if (scriptProblem) {
      setValues({ ...working });
      setError(scriptProblem);
      return;
    }
    setValues({ ...working });
    setSaving(true);
    setError(null);
    try {
      const saved = await saveRecord(table.id, working, editingId ?? undefined);
      setRecords((current) => {
        const without = current.filter((record) => record.id !== saved.id);
        return [saved, ...without];
      });
      if (mode === "stay") {
        showRecord(await fetchRecord(table.id, saved.id));
        setRefresh((value) => value + 1);
      } else if (mode === "new") {
        startCreate();
      } else {
        closeForm();
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the record");
    } finally {
      setSaving(false);
    }
  }

  async function removeRecords(ids: string[]) {
    if (!table) {
      return;
    }
    for (const id of ids) {
      await deleteRecord(table.id, id);
      setRecords((current) => current.filter((record) => record.id !== id));
    }
  }

  async function deleteCurrent() {
    if (!editingId || !window.confirm("Delete this record?")) {
      return;
    }
    try {
      await removeRecords([editingId]);
      closeForm();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to delete the record");
    }
  }

  const fieldLabels = useMemo(
    () => Object.fromEntries((table?.fields ?? []).map((field) => [field.name, field.label])),
    [table],
  );

  const sortState = useMemo(
    () => ({ field: listLayout?.sortField ?? null, direction: listLayout?.sortDirection ?? ("ASC" as const) }),
    [listLayout?.sortField, listLayout?.sortDirection],
  );

  function cell(field: FieldDefinition, record: DataRecord): string {
    const value = record.values[field.name] ?? "";
    if (field.type !== "REFERENCE" || value === "") {
      return value;
    }
    if (field.referenceTarget === "PERSON") {
      return assignees.find((person) => person.id === value)?.displayName ?? value.slice(0, 8);
    }
    if (field.referenceTarget === "GROUP") {
      return groups.find((group) => group.id === value)?.name ?? value.slice(0, 8);
    }
    if (field.referenceTarget === "TASK") {
      return records.find((item) => item.id === value)?.values.number ?? value.slice(0, 8);
    }
    const target = (references[field.referenceTableId ?? ""] ?? []).find((item) => item.id === value);
    return target ? recordLabel(target) : value.slice(0, 8);
  }

  async function onAddField(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!table) {
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const updated = await addFields(table.id, [{
        label: newLabel.trim(),
        type: newType,
        required: newRequired,
        helpText: newHelpText.trim() || undefined,
        choices: newType === "CHOICE" ? newChoices.split(",").map((choice) => choice.trim()).filter(Boolean) : undefined,
        referenceTableId: newType === "REFERENCE" ? newReference : undefined,
        journalKind: newType === "JOURNAL" && newJournal ? newJournal : undefined,
      }]);
      const [loadedForm, loadedList] = await Promise.all([fetchForm(table.id), fetchListLayout(table.id)]);
      setTable(updated);
      setForm(loadedForm);
      setListLayout(loadedList);
      setValues((current) => ({ ...emptyValues(updated), ...current }));
      setNewLabel("");
      setNewHelpText("");
      setNewChoices("");
      setNewReference("");
      setNewJournal("");
      setNewRequired(false);
      setNewType("TEXT");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to add the field");
    } finally {
      setSaving(false);
    }
  }

  function showWorkNotes(field: FieldDefinition): boolean {
    if (!table?.extendsTask || field.journalKind !== "WORK_NOTE") {
      return true;
    }
    if (!editingId) {
      return user?.role === "ADMIN";
    }
    return records.find((record) => record.id === editingId)?.workNotesVisible !== false;
  }

  function choose(field: FieldDefinition, placeholder: string, options: Array<{ value: string; label: string }>, locked: boolean) {
    return (
      <select
        id={field.name}
        className="form-select"
        value={values[field.name] ?? ""}
        disabled={locked}
        onChange={(event) => applyFieldChange(field.name, event.target.value)}
      >
        <option value="">{placeholder}</option>
        {options.map((option) => (
          <option key={option.value} value={option.value}>{option.label}</option>
        ))}
      </select>
    );
  }

  function renderField(field: FieldDefinition) {
    if (!table || !showWorkNotes(field)) {
      return null;
    }
    const serverOwned = isServerOwned(field);
    const locked = fieldReadOnly(field.name);
    const mandatory = fieldForced(field.name);
    const reason = readOnlyReason(field);
    const requiredHint = mandatoryReason(field);
    const latest = editingId ? records.find((record) => record.id === editingId)?.values[field.name] : "";
    return (
      <div className="form-field-block" data-form-field={field.name} data-mandatory={mandatory ? "true" : "false"} data-readonly={locked ? "true" : "false"}>
        <label className="form-label" htmlFor={field.name}>
          {mandatory ? <span className="sn-required" aria-hidden="true">*</span> : null}
          {field.label}
        </label>
        {field.helpText ? <p className="form-field-annotation" data-field-annotation="true">{field.helpText}</p> : null}
        {field.inherited ? <div className="text-secondary small mb-1">From the parent table</div> : null}
        {field.type === "CHOICE" ? choose(field, "-- None --", field.choices.map((item) => ({ value: item, label: item })), locked) : null}
        {field.type === "BOOLEAN" ? (
          <select
            id={field.name}
            className="form-select"
            value={values[field.name] ?? "false"}
            disabled={locked}
            aria-required={mandatory}
            onChange={(event) => applyFieldChange(field.name, event.target.value)}
          >
            <option value="true">True</option>
            <option value="false">False</option>
          </select>
        ) : null}
        {field.type === "REFERENCE" && field.referenceTarget === "PERSON"
          ? choose(field, "-- None --", assignees.map((person) => ({ value: person.id, label: person.displayName })), locked)
          : null}
        {field.type === "REFERENCE" && field.referenceTarget === "GROUP"
          ? choose(field, "-- None --", groups.map((group) => ({ value: group.id, label: group.name })), locked)
          : null}
        {field.type === "REFERENCE" && field.referenceTarget === "TASK"
          ? choose(field, "-- None --", records.filter((record) => record.id !== editingId).map((record) => ({ value: record.id, label: record.values.number || recordLabel(record) })), locked)
          : null}
        {field.type === "REFERENCE" && field.referenceTarget === "TABLE"
          ? choose(field, "-- None --", (references[field.referenceTableId ?? ""] ?? []).map((record) => ({ value: record.id, label: recordLabel(record) })), locked)
          : null}
        {field.type === "JOURNAL" ? (
          <>
            {latest ? <p className="text-secondary small">{latest}</p> : null}
            <textarea
              id={field.name}
              className="form-control"
              rows={3}
              placeholder={field.journalKind === "WORK_NOTE" ? "Work notes" : "Additional comments"}
              value={values[field.name] ?? ""}
              readOnly={locked}
              aria-required={mandatory}
              onChange={(event) => applyFieldChange(field.name, event.target.value)}
            />
          </>
        ) : null}
        {field.type !== "CHOICE" && field.type !== "BOOLEAN" && field.type !== "REFERENCE" && field.type !== "JOURNAL" ? (
          <input
            id={field.name}
            className="form-control"
            type={serverOwned ? "text" : inputType(field)}
            value={values[field.name] ?? ""}
            readOnly={locked}
            aria-required={mandatory}
            placeholder={serverOwned && field.name === "number" ? "Assigned when you save" : undefined}
            onChange={(event) => applyFieldChange(field.name, event.target.value)}
          />
        ) : null}
        {reason ? <p className="form-field-reason" data-readonly-reason="true">{reason}</p> : null}
        {!reason && requiredHint && requiredHint !== "Required" ? (
          <p className="form-field-reason form-field-reason--mandatory" data-mandatory-reason="true">{requiredHint}</p>
        ) : null}
      </div>
    );
  }

  function inputType(field: FieldDefinition): string {
    if (field.type === "NUMBER") {
      return "number";
    }
    if (field.type === "DATE") {
      return "date";
    }
    if (field.type === "DATE_TIME") {
      return "datetime-local";
    }
    return "text";
  }

  const admin = user?.role === "ADMIN";
  const heading = editingId
    ? (values.number || values.short_description || (table ? firstText(table, values) : "") || "Record")
    : table ? `New ${table.label.toLowerCase()}` : "";
  const workspaceTabs = [
    ...sections.map((section, index) => ({
      key: `section:${index}`,
      label: section.name,
      count: null as number | null,
      kind: "section" as const,
      sectionIndex: index,
    })),
    ...(editingId
      ? relatedRows.map((related) => ({
          key: `related:${related.label}`,
          label: related.label,
          count: related.records.length,
          kind: "related" as const,
          sectionIndex: -1,
        }))
      : []),
    ...(editingId ? [{ key: "files", label: "Attachments", count: attachments.length, kind: "files" as const, sectionIndex: -1 }] : []),
    ...(editingId && table?.extendsTask
      ? [{ key: "knowledge", label: "Knowledge", count: taskKnowledge.length, kind: "knowledge" as const, sectionIndex: -1 }]
      : []),
    ...(editingId && clocks.length > 0
      ? [{ key: "clocks", label: "SLA clocks", count: clocks.length, kind: "clocks" as const, sectionIndex: -1 }]
      : []),
  ];
  const currentTab = workspaceTabs.some((tab) => tab.key === activeTab)
    ? activeTab
    : (workspaceTabs[0]?.key ?? "section:0");
  const activeWorkspace = workspaceTabs.find((tab) => tab.key === currentTab) ?? workspaceTabs[0] ?? null;
  const showWorkspaceTabs = workspaceTabs.length > 1 || Boolean(editingId && (relatedRows.length > 0 || attachments.length > 0 || taskKnowledge.length > 0 || clocks.length > 0 || table?.extendsTask));
  const visibleColumns = table ? listColumns(table, listLayout) : [];

  return (
    <AppShell workspace={designing ? "studio" : "work"}>
      {table ? (
        <div className="d-flex flex-wrap gap-2 mb-3">
          {designing ? (
            <>
              <span className="status-pill">Studio</span>
              <Link className="btn btn-outline-secondary btn-sm" to={`/tables/${table.id}`}>Open records in Work</Link>
            </>
          ) : admin ? (
            <Link className="btn btn-outline-secondary btn-sm" to={`/studio/tables/${table.id}`}>Configure in Studio</Link>
          ) : null}
        </div>
      ) : null}
      {!table && !error ? <p className="page-status">Loading table…</p> : null}
      {error && !(creating || editingId) ? <div className="alert alert-danger">{error}</div> : null}
      {table && (creating || editingId) ? (
        <RecordFormShell
          title={heading}
          mode={editingId ? "update" : "create"}
          tableLabel={table.label}
          pending={saving}
          formError={error}
          canCustomizeLayout={admin}
          onCustomizeLayout={() => setLayoutOpen(true)}
          onCancel={closeForm}
          onSave={() => void save(editingId ? "stay" : "close")}
          onSaveAndNew={editingId ? undefined : () => void save("new")}
          onDelete={editingId && admin ? () => void deleteCurrent() : undefined}
          secondaryActions={(
            <div className="form-template-bar" data-form-templates="true">
              <select
                className="form-select form-select-sm"
                aria-label="Apply form template"
                value=""
                disabled={templateBusy}
                onChange={(event) => {
                  applyFormTemplate(event.target.value);
                  event.target.value = "";
                }}
              >
                <option value="">Apply template…</option>
                {formTemplates.map((template) => (
                  <option key={template.id} value={template.id}>{template.name}</option>
                ))}
              </select>
              <input
                className="form-control form-control-sm"
                aria-label="Template name"
                placeholder="e.g. Password reset"
                value={templateName}
                disabled={templateBusy}
                onChange={(event) => setTemplateName(event.target.value)}
              />
              <button className="btn btn-outline-secondary btn-sm" type="button" disabled={templateBusy} onClick={() => void rememberFormTemplate()}>
                Save as template
              </button>
              {formTemplates.length > 0 ? (
                <select
                  className="form-select form-select-sm"
                  aria-label="Remove form template"
                  value=""
                  disabled={templateBusy}
                  onChange={(event) => {
                    const id = event.target.value;
                    event.target.value = "";
                    if (id) {
                      void removeFormTemplate(id);
                    }
                  }}
                >
                  <option value="">Remove template…</option>
                  {formTemplates.map((template) => (
                    <option key={template.id} value={template.id}>{template.name}</option>
                  ))}
                </select>
              ) : null}
            </div>
          )}
          related={editingId ? (
            <ActivityStream
              entries={history}
              labels={fieldLabels}
              canComment={Boolean(table.fields.find((field) => field.journalKind === "COMMENT"))}
              canWorkNote={Boolean(table.fields.find((field) => field.journalKind === "WORK_NOTE" && showWorkNotes(field)))}
              pending={saving}
              onPost={async (kind, body) => {
                const commentField = table.fields.find((field) => field.journalKind === "COMMENT")?.name;
                const workNoteField = table.fields.find((field) => field.journalKind === "WORK_NOTE")?.name;
                const targetField = kind === "COMMENT" ? commentField : workNoteField;
                if (!targetField) {
                  throw new Error("This table has no journal field for that note type");
                }
                const current = await fetchRecord(table.id, editingId);
                const payload: Record<string, string> = { ...current.values };
                for (const field of table.fields) {
                  if (field.type === "JOURNAL") {
                    payload[field.name] = field.name === targetField ? body : "";
                  } else if (field.type === "DATE_TIME" && payload[field.name]) {
                    payload[field.name] = payload[field.name].slice(0, 16);
                  }
                }
                const saved = await saveRecord(table.id, payload, editingId);
                setRecords((existing) => {
                  const without = existing.filter((record) => record.id !== saved.id);
                  return [saved, ...without];
                });
                const loaded = await fetchHistory(table.id, editingId);
                setHistory(loaded);
                setRefresh((value) => value + 1);
              }}
            />
          ) : null}
        >
          <div className="form-workspace" data-form-workspace="true">
            {showWorkspaceTabs ? (
              <div className="sn-section-tabs zoho-section-tabs form-workspace-tabs" role="tablist" data-form-workspace-tabs="true">
                {workspaceTabs.map((tab) => (
                  <button
                    key={tab.key}
                    type="button"
                    role="tab"
                    aria-selected={tab.key === currentTab}
                    className={tab.key === currentTab ? "is-active" : undefined}
                    data-form-tab={tab.kind}
                    onClick={() => setActiveTab(tab.key)}
                  >
                    {tab.label}
                    {typeof tab.count === "number" ? <span className="sn-count">{tab.count}</span> : null}
                  </button>
                ))}
              </div>
            ) : null}

            {activeWorkspace?.kind === "section" || (!activeWorkspace && sections[0]) ? (
              sections.map((section, index) => {
                const visible = !showWorkspaceTabs || (activeWorkspace?.kind === "section" && activeWorkspace.sectionIndex === index) || (!showWorkspaceTabs && index === 0);
                if (!visible) {
                  return null;
                }
                return (
                  <div key={section.name} data-form-section-panel={section.name}>
                    {section.annotation ? (
                      <div className="form-section-annotation" data-section-annotation="true">
                        {section.annotation}
                      </div>
                    ) : null}
                    <RecordFormSection title={section.name} hideTitle={showWorkspaceTabs}>
                      {section.fields.map((name) => {
                        const field = table.fields.find((item) => item.name === name);
                        if (!field || !showWorkNotes(field) || fieldHidden(field.name)) {
                          return null;
                        }
                        return (
                          <div className={`zoho-create-col ${field.type === "JOURNAL" ? "span-2" : ""}`} key={field.name}>
                            {renderField(field)}
                          </div>
                        );
                      })}
                    </RecordFormSection>
                  </div>
                );
              })
            ) : null}

            {activeWorkspace?.kind === "related" ? (
              <div className="form-related-panel" data-form-related-panel="true">
                {relatedRows.filter((related) => `related:${related.label}` === currentTab).map((related) => (
                  <div className="record-table form-related-table" key={related.label}>
                    <div className="form-related-head">
                      <h3>{related.label}</h3>
                      <span className="text-secondary">{related.records.length} {related.records.length === 1 ? "record" : "records"}</span>
                    </div>
                    {related.records.length === 0 ? (
                      <p className="text-secondary p-3 mb-0">No related records yet.</p>
                    ) : (
                      <table className="table mb-0">
                        <thead>
                          <tr>
                            {related.columns.map((column) => <th key={column.name}>{column.label}</th>)}
                            <th className="form-related-actions-col">Open</th>
                          </tr>
                        </thead>
                        <tbody>
                          {related.records.map((record) => (
                            <tr key={record.id}>
                              {related.columns.map((column, columnIndex) => (
                                <td key={column.name}>
                                  {columnIndex === 0 ? (
                                    <Link className="record-name" to={`/tables/${related.tableId}?open=${record.id}`}>
                                      {record.values[column.name] || "(empty)"}
                                    </Link>
                                  ) : (record.values[column.name] || "")}
                                </td>
                              ))}
                              <td>
                                <Link className="btn btn-outline-secondary btn-sm" to={`/tables/${related.tableId}?open=${record.id}`}>
                                  Open
                                </Link>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    )}
                  </div>
                ))}
              </div>
            ) : null}

            {activeWorkspace?.kind === "files" ? (
              <div className="form-related-panel p-3" data-form-files-panel="true">
                <input
                  className="form-control"
                  type="file"
                  onChange={(event) => {
                    const file = event.target.files?.[0];
                    event.target.value = "";
                    if (!file || !editingId) {
                      return;
                    }
                    uploadAttachment(table.id, editingId, file)
                      .then((saved) => setAttachments((current) => [...current, saved]))
                      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to attach the file"));
                  }}
                />
                <ul className="mt-3 mb-0">
                  {attachments.map((file) => (
                    <li key={file.id}>
                      <a href={`/api/tables/${table.id}/records/${editingId}/attachments/${file.id}`}>{file.fileName}</a>
                      {" "}
                      <button
                        className="btn btn-link btn-sm p-0 align-baseline"
                        type="button"
                        onClick={() => {
                          if (!editingId || !window.confirm(`Remove ${file.fileName}?`)) {
                            return;
                          }
                          deleteAttachment(table.id, editingId, file.id)
                            .then(() => setAttachments((current) => current.filter((item) => item.id !== file.id)))
                            .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to remove the file"));
                        }}
                      >
                        Remove
                      </button>
                    </li>
                  ))}
                </ul>
                {attachments.length === 0 ? <p className="text-secondary mt-3 mb-0">No attachments yet.</p> : null}
              </div>
            ) : null}

            {activeWorkspace?.kind === "knowledge" ? (
              <div className="form-related-panel p-3" data-form-knowledge-panel="true">
                <h3 className="h6">Related articles</h3>
                {taskKnowledge.length === 0 ? (
                  <p className="text-secondary">No knowledge articles attached yet.</p>
                ) : (
                  <ul className="mb-3" data-task-knowledge-links="true">
                    {taskKnowledge.map((link) => (
                      <li key={link.id}>
                        <strong>{link.number}</strong> · {link.title}
                        {link.knowledgeBaseName ? <span className="text-secondary"> · {link.knowledgeBaseName}</span> : null}
                        {" "}
                        <button
                          className="btn btn-link btn-sm p-0 align-baseline"
                          type="button"
                          disabled={knowledgeBusy}
                          onClick={() => {
                            if (!window.confirm(`Remove ${link.number}?`)) {
                              return;
                            }
                            setKnowledgeBusy(true);
                            detachTaskKnowledge(link.id)
                              .then(() => setTaskKnowledge((current) => current.filter((row) => row.id !== link.id)))
                              .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to remove the article"))
                              .finally(() => setKnowledgeBusy(false));
                          }}
                        >
                          Remove
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
                <div className="d-flex flex-wrap gap-2 align-items-end mb-2">
                  <div className="flex-grow-1" style={{ minWidth: 220 }}>
                    <label className="form-label" htmlFor="task-knowledge-search">Search published knowledge</label>
                    <input
                      id="task-knowledge-search"
                      className="form-control"
                      value={knowledgeQuery}
                      placeholder="Title or keyword"
                      onChange={(event) => setKnowledgeQuery(event.target.value)}
                      onKeyDown={(event) => {
                        if (event.key === "Enter") {
                          event.preventDefault();
                          const q = knowledgeQuery.trim();
                          if (!q) {
                            setKnowledgeHits([]);
                            return;
                          }
                          setKnowledgeBusy(true);
                          searchKnowledge(q)
                            .then(setKnowledgeHits)
                            .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to search knowledge"))
                            .finally(() => setKnowledgeBusy(false));
                        }
                      }}
                    />
                  </div>
                  <button
                    className="btn btn-outline-secondary btn-sm"
                    type="button"
                    disabled={knowledgeBusy || !knowledgeQuery.trim()}
                    onClick={() => {
                      const q = knowledgeQuery.trim();
                      if (!q) {
                        setKnowledgeHits([]);
                        return;
                      }
                      setKnowledgeBusy(true);
                      searchKnowledge(q)
                        .then(setKnowledgeHits)
                        .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to search knowledge"))
                        .finally(() => setKnowledgeBusy(false));
                    }}
                  >
                    Search
                  </button>
                </div>
                {knowledgeHits.length > 0 ? (
                  <ul className="mb-0" data-task-knowledge-hits="true">
                    {knowledgeHits.map((hit) => {
                      const attached = taskKnowledge.some((link) => link.articleId === hit.id);
                      return (
                        <li key={hit.id}>
                          <strong>{hit.number}</strong> · {hit.title}
                          <span className="text-secondary"> · {hit.knowledgeBaseName}</span>
                          {" "}
                          <button
                            className="btn btn-accent btn-sm"
                            type="button"
                            disabled={knowledgeBusy || attached || !editingId}
                            onClick={() => {
                              if (!editingId) {
                                return;
                              }
                              setKnowledgeBusy(true);
                              attachTaskKnowledge({ tableId: table.id, recordId: editingId, articleId: hit.id })
                                .then((saved) => {
                                  setTaskKnowledge((current) => [...current, saved]);
                                  setError(null);
                                })
                                .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to attach the article"))
                                .finally(() => setKnowledgeBusy(false));
                            }}
                          >
                            {attached ? "Attached" : "Attach"}
                          </button>
                          {hit.snippet ? <div className="text-secondary small">{hit.snippet}</div> : null}
                        </li>
                      );
                    })}
                  </ul>
                ) : null}
              </div>
            ) : null}

            {activeWorkspace?.kind === "clocks" ? (
              <ul className="form-related-panel p-3 mb-0" data-form-clocks-panel="true">
                {clocks.map((clock) => (
                  <li key={clock.name}>
                    <strong>{clock.name}</strong>
                    {clock.breachedAt ? ` breached ${new Date(clock.breachedAt).toLocaleString()}` : clock.pausedAt ? " paused" : ` running, due ${new Date(clock.breachAt).toLocaleString()}`}
                  </li>
                ))}
              </ul>
            ) : null}
          </div>
        </RecordFormShell>
      ) : null}
      {table && !creating && !editingId ? (
        <>
          <ListView
            tableId={table.id}
            title={table.label}
            fields={table.fields}
            columns={visibleColumns}
            records={records}
            cell={cell}
            initialSort={sortState}
            canDelete={admin}
            onNew={startCreate}
            onOpen={(record) => openRecord(record.id)}
            onDelete={removeRecords}
            onRecordsChange={(updated) => {
              setRecords((current) => {
                const byId = new Map(updated.map((record) => [record.id, record]));
                return current.map((record) => byId.get(record.id) ?? record);
              });
            }}
            onCustomizeList={admin ? () => setLayoutOpen(true) : undefined}
            tools={designing && admin ? (
              <button
                className="btn btn-outline-secondary btn-sm"
                type="button"
                aria-expanded={importOpen}
                onClick={() => setImportOpen((open) => !open)}
              >
                {importOpen ? "Hide import" : "Import"}
              </button>
            ) : null}
            extra={designing && admin && importOpen ? (
              <ImportRows
                tableId={table.id}
                tableLabel={table.label}
                fields={table.fields.map((field) => ({ name: field.name, label: field.label }))}
                onClose={() => setImportOpen(false)}
                onLoaded={() => {
                  void fetchRecords(table.id).then(setRecords).catch(() => setRecords([]));
                }}
              />
            ) : null}
          />
          {designing && admin ? <AccessRulesEditor tableId={table.id} fields={table.fields} /> : null}
          {designing && admin && form && listLayout && !layoutOpen ? (
            <div className="mb-4">
              <TableLayoutEditor
                table={table}
                tables={tables}
                form={form}
                list={listLayout}
                related={relatedLists}
                onSaved={async () => {
                  const [loadedForm, loadedList, loadedRelated, loadedRecords] = await Promise.all([
                    fetchForm(table.id),
                    fetchListLayout(table.id),
                    fetchRelatedLists(table.id),
                    fetchRecords(table.id),
                  ]);
                  setForm(loadedForm);
                  setListLayout(loadedList);
                  setRelatedLists(loadedRelated);
                  setRecords(loadedRecords);
                }}
              />
            </div>
          ) : null}
          {designing && admin && table ? (
            <form
              className="panel mb-4"
              onSubmit={(event) => {
                event.preventDefault();
                setSaving(true);
                setError(null);
                void createUiPolicy(table.id, {
                  conditions: policyConditions.map((condition) => ({
                    field: condition.field,
                    operator: "is",
                    value: condition.value,
                  })),
                  thenField,
                  effect: policyEffect,
                })
                  .then((created) => {
                    setPolicies((current) => [...current, created]);
                    setPolicyConditions([{ field: "", value: "" }]);
                  })
                  .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to save the rule"))
                  .finally(() => setSaving(false));
              }}
            >
              <h2 className="h5">Form rule</h2>
              <p className="text-secondary">When every listed condition is true, hide another field, make it required, or keep it read-only. Hide wins.</p>
              {policyConditions.map((condition, index) => (
                <div className="row g-3 mb-2" key={`policy-condition-${index}`}>
                  <div className="col-md-4">
                    <label className="form-label" htmlFor={`policy-when-${index}`}>When</label>
                    <select
                      id={`policy-when-${index}`}
                      className="form-select"
                      value={condition.field}
                      onChange={(event) => setPolicyConditions((current) => current.map((item, itemIndex) => (
                        itemIndex === index ? { ...item, field: event.target.value } : item
                      )))}
                      required
                    >
                      <option value="">Choose a field</option>
                      {table.fields.filter((field) => field.type !== "JOURNAL").map((field) => (
                        <option key={field.name} value={field.name}>{field.label}</option>
                      ))}
                    </select>
                  </div>
                  <div className="col-md-4">
                    <label className="form-label" htmlFor={`policy-value-${index}`}>Is</label>
                    <input
                      id={`policy-value-${index}`}
                      className="form-control"
                      value={condition.value}
                      onChange={(event) => setPolicyConditions((current) => current.map((item, itemIndex) => (
                        itemIndex === index ? { ...item, value: event.target.value } : item
                      )))}
                      required
                    />
                  </div>
                  <div className="col-md-4 d-flex align-items-end gap-2">
                    {policyConditions.length > 1 ? (
                      <button
                        className="btn btn-outline-secondary btn-sm"
                        type="button"
                        onClick={() => setPolicyConditions((current) => current.filter((_, itemIndex) => itemIndex !== index))}
                      >
                        Remove
                      </button>
                    ) : null}
                    {index === policyConditions.length - 1 ? (
                      <button
                        className="btn btn-outline-secondary btn-sm"
                        type="button"
                        onClick={() => setPolicyConditions((current) => [...current, { field: "", value: "" }])}
                      >
                        Add condition
                      </button>
                    ) : null}
                  </div>
                </div>
              ))}
              <div className="row g-3">
                <div className="col-md-6">
                  <label className="form-label" htmlFor="policy-then">Change</label>
                  <select id="policy-then" className="form-select" value={thenField} onChange={(event) => setThenField(event.target.value)} required>
                    <option value="">Choose a field</option>
                    {table.fields.map((field) => <option key={field.name} value={field.name}>{field.label}</option>)}
                  </select>
                </div>
                <div className="col-md-6">
                  <label className="form-label" htmlFor="policy-effect">Effect</label>
                  <select id="policy-effect" className="form-select" value={policyEffect} onChange={(event) => setPolicyEffect(event.target.value as "HIDE" | "REQUIRE" | "READ_ONLY")}>
                    <option value="REQUIRE">Required</option>
                    <option value="HIDE">Hidden</option>
                    <option value="READ_ONLY">Read-only</option>
                  </select>
                </div>
              </div>
              <button className="btn btn-accent mt-3" type="submit" disabled={saving}>Save rule</button>
              {policies.length > 0 ? (
                <ul className="mt-3 mb-0">
                  {policies.map((policy) => {
                    const when = policyConditionsOf(policy).map((condition) => {
                      const label = table.fields.find((field) => field.name === condition.field)?.label ?? condition.field;
                      return `${label} is ${condition.value}`;
                    }).join(" and ");
                    const then = table.fields.find((field) => field.name === policy.thenField)?.label ?? policy.thenField;
                    const effectLabel = policy.effect === "HIDE" ? "hidden" : policy.effect === "READ_ONLY" ? "read-only" : "required";
                    return <li key={policy.id}>When {when}, {then} is {effectLabel}</li>;
                  })}
                </ul>
              ) : null}
            </form>
          ) : null}
          {designing && admin && table ? (
            <form
              className="panel mb-4"
              onSubmit={(event) => {
                event.preventDefault();
                setSaving(true);
                setError(null);
                void createClientScript(table.id, {
                  name: scriptName.trim(),
                  whenType: scriptWhen,
                  fieldName: scriptWhen === "ON_CHANGE" ? scriptField : undefined,
                  script: scriptBody,
                  active: true,
                })
                  .then((created) => {
                    setClientScripts((current) => [...current, created]);
                    setScriptName("");
                  })
                  .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to save the script"))
                  .finally(() => setSaving(false));
              }}
            >
              <h2 className="h5">Client script</h2>
              <p className="text-secondary">
                Runs in the browser with <code>g_form</code> only: getValue, setValue, addErrorMessage, clearMessages, isNewRecord.
                On change scripts receive <code>control</code> as the field name. On submit may <code>return false</code> to cancel.
              </p>
              <div className="row g-3">
                <div className="col-md-4">
                  <label className="form-label" htmlFor="script-name">Name</label>
                  <input id="script-name" className="form-control" value={scriptName} onChange={(event) => setScriptName(event.target.value)} required />
                </div>
                <div className="col-md-4">
                  <label className="form-label" htmlFor="script-when">When</label>
                  <select id="script-when" className="form-select" value={scriptWhen} onChange={(event) => setScriptWhen(event.target.value as ClientScriptWhen)}>
                    <option value="ON_LOAD">On load</option>
                    <option value="ON_CHANGE">On change</option>
                    <option value="ON_SUBMIT">On submit</option>
                  </select>
                </div>
                <div className="col-md-4">
                  <label className="form-label" htmlFor="script-field">Field</label>
                  <select
                    id="script-field"
                    className="form-select"
                    value={scriptField}
                    onChange={(event) => setScriptField(event.target.value)}
                    disabled={scriptWhen !== "ON_CHANGE"}
                    required={scriptWhen === "ON_CHANGE"}
                  >
                    <option value="">Choose a field</option>
                    {table.fields.filter((field) => field.type !== "JOURNAL").map((field) => (
                      <option key={field.name} value={field.name}>{field.label}</option>
                    ))}
                  </select>
                </div>
              </div>
              <div className="mt-3">
                <label className="form-label" htmlFor="script-body">Script</label>
                <textarea
                  id="script-body"
                  className="form-control font-monospace"
                  rows={6}
                  value={scriptBody}
                  onChange={(event) => setScriptBody(event.target.value)}
                  required
                />
              </div>
              <button className="btn btn-accent mt-3" type="submit" disabled={saving}>Save script</button>
              {clientScripts.length > 0 ? (
                <ul className="mt-3 mb-0">
                  {clientScripts.map((script) => {
                    const fieldLabel = script.fieldName
                      ? (table.fields.find((field) => field.name === script.fieldName)?.label ?? script.fieldName)
                      : null;
                    const whenLabel = script.whenType === "ON_LOAD" ? "on load" : script.whenType === "ON_SUBMIT" ? "on submit" : `on change of ${fieldLabel}`;
                    return <li key={script.id}>{script.name} ({whenLabel}){script.active ? "" : " — inactive"}</li>;
                  })}
                </ul>
              ) : null}
            </form>
          ) : null}
          {designing && admin ? (
            <form className="panel" onSubmit={onAddField}>
              <h2 className="h5">Add a field</h2>
              <p className="text-secondary">This adds a column and keeps the records already saved.</p>
              <div className="row g-3">
                <div className="col-md-3">
                  <label className="form-label" htmlFor="newLabel">Label</label>
                  <input id="newLabel" className="form-control" value={newLabel} onChange={(event) => setNewLabel(event.target.value)} required />
                </div>
                <div className="col-md-3">
                  <label className="form-label" htmlFor="newType">Type</label>
                  <select id="newType" className="form-select" value={newType} onChange={(event) => setNewType(event.target.value as FieldType)}>
                    {fieldTypes.map((type) => (
                      <option key={type.value} value={type.value}>{type.label}</option>
                    ))}
                  </select>
                </div>
                <div className="col-md-4">
                  <label className="form-label" htmlFor="newDetails">Details</label>
                  {newType === "CHOICE" ? (
                    <input id="newDetails" className="form-control" placeholder="Red, Blue" value={newChoices} onChange={(event) => setNewChoices(event.target.value)} required />
                  ) : null}
                  {newType === "REFERENCE" ? (
                    <select id="newDetails" className="form-select" value={newReference} onChange={(event) => setNewReference(event.target.value)} required>
                      <option value="">Choose a table</option>
                      {tables.map((item) => (
                        <option key={item.id} value={item.id}>{item.label}</option>
                      ))}
                    </select>
                  ) : null}
                  {newType === "JOURNAL" ? (
                    <select id="newDetails" className="form-select" value={newJournal} onChange={(event) => setNewJournal(event.target.value as JournalKind)} required>
                      <option value="">Comments or work notes</option>
                      <option value="COMMENT">Comments</option>
                      <option value="WORK_NOTE">Work notes</option>
                    </select>
                  ) : null}
                  {newType !== "CHOICE" && newType !== "REFERENCE" && newType !== "JOURNAL" ? (
                    <input id="newDetails" className="form-control" value="" disabled />
                  ) : null}
                </div>
                <div className="col-md-2">
                  <label className="required-toggle mt-4">
                    <input type="checkbox" checked={newRequired} onChange={(event) => setNewRequired(event.target.checked)} />
                    Required
                  </label>
                </div>
                <div className="col-12">
                  <label className="form-label" htmlFor="newHelp">Field annotation</label>
                  <input
                    id="newHelp"
                    className="form-control"
                    placeholder="Optional help text under the field label"
                    value={newHelpText}
                    onChange={(event) => setNewHelpText(event.target.value)}
                  />
                </div>
              </div>
              <button className="btn btn-accent mt-3" type="submit" disabled={saving}>Add field</button>
            </form>
          ) : null}
        </>
      ) : null}
      {table ? null : <Link className="back-link" to={designing ? "/tables" : "/home"}>{designing ? "All tables" : "Work home"}</Link>}
      {layoutOpen && table && form && listLayout && admin ? (
        <div className="layout-modal-backdrop" role="dialog" aria-modal="true" aria-label="Customize form and list layout">
          <div className="layout-modal">
            <div className="layout-modal-head">
              <div>
                <h2 className="h5 mb-1">Customize {table.label}</h2>
                <p className="text-secondary mb-0">Form sections, list columns, sort, and related lists — same idea as CRM page layout.</p>
              </div>
              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => setLayoutOpen(false)}>Close</button>
            </div>
            <div className="layout-modal-body">
              <TableLayoutEditor
                table={table}
                tables={tables}
                form={form}
                list={listLayout}
                related={relatedLists}
                onSaved={async () => {
                  const [loadedForm, loadedList, loadedRelated, loadedRecords] = await Promise.all([
                    fetchForm(table.id),
                    fetchListLayout(table.id),
                    fetchRelatedLists(table.id),
                    fetchRecords(table.id),
                  ]);
                  setForm(loadedForm);
                  setListLayout(loadedList);
                  setRelatedLists(loadedRelated);
                  setRecords(loadedRecords);
                  setLayoutOpen(false);
                }}
              />
            </div>
          </div>
        </div>
      ) : null}
    </AppShell>
  );
}

function listColumns(table: DataTable, layout: ListLayout | null): FieldDefinition[] {
  const names = layout?.columns.length ? layout.columns : table.fields.map((field) => field.name);
  return names
    .map((name) => table.fields.find((field) => field.name === name))
    .filter((field): field is FieldDefinition => Boolean(field));
}

function recordLabel(record: DataRecord): string {
  const text = Object.values(record.values).find((value) => value);
  return text || record.id;
}

function firstText(table: DataTable, values: Record<string, string>): string {
  for (const field of table.fields) {
    if (field.type === "TEXT" && values[field.name]) {
      return values[field.name];
    }
  }
  return "";
}
