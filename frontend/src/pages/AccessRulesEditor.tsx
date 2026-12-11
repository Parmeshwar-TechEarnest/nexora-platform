import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { deleteAccessRule, fetchAccessRules, fetchDirectoryRoles, fetchGroups, saveAccessRule } from "../api";
import type { AccessRule, DirectoryRole, FieldDefinition, Group } from "../api";
import { needsValue, operatorsFor } from "../listQuery";
import type { Operator } from "../listQuery";

const operations: AccessRule["operation"][] = ["CREATE", "READ", "WRITE", "DELETE", "EXECUTE"];

type RowMode = "" | "OPENED_FOR_ME" | "ASSIGNMENT_GROUP" | "PUBLISHED" | "CUSTOM";

export function AccessRulesEditor({ tableId, fields }: { tableId: string; fields: FieldDefinition[] }) {
  const filterable = fields.filter((field) => field.type !== "JOURNAL");
  const [rules, setRules] = useState<AccessRule[]>([]);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [operation, setOperation] = useState<AccessRule["operation"]>("READ");
  const [decision, setDecision] = useState<AccessRule["decision"]>("ALLOW");
  const [subjectKind, setSubjectKind] = useState<AccessRule["subjectKind"]>("ROLE");
  const [roleName, setRoleName] = useState("EMPLOYEE");
  const [groupId, setGroupId] = useState("");
  const [fieldName, setFieldName] = useState("");
  const [rowMode, setRowMode] = useState<RowMode>("");
  const [conditionField, setConditionField] = useState(filterable[0]?.name ?? "");
  const [conditionOperator, setConditionOperator] = useState<Operator>("is");
  const [conditionValue, setConditionValue] = useState("");
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchAccessRules(tableId).then(setRules).catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load rules"));
    fetchDirectoryRoles().then(setRoles).catch(() => setRoles([]));
    fetchGroups().then((loaded) => {
      setGroups(loaded);
      if (loaded[0]) {
        setGroupId(loaded[0].id);
      }
    }).catch(() => setGroups([]));
  }, [tableId]);

  const conditionFieldDef = filterable.find((field) => field.name === conditionField);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    try {
      const custom = rowMode === "CUSTOM";
      if (custom && !conditionField) {
        setError("Choose a field on this table");
        return;
      }
      if (custom && needsValue(conditionOperator) && !conditionValue.trim()) {
        setError("Enter a value to filter by");
        return;
      }
      const saved = await saveAccessRule(tableId, {
        operation,
        decision,
        subjectKind,
        roleName: subjectKind === "ROLE" ? roleName : undefined,
        groupId: subjectKind === "GROUP" ? groupId : undefined,
        fieldName: fieldName || undefined,
        rowCondition: !custom && rowMode ? rowMode : undefined,
        conditions: custom
          ? [{ field: conditionField, operator: conditionOperator, value: conditionValue.trim() }]
          : undefined,
      });
      setRules((current) => [...current, saved]);
      setFieldName("");
      setRowMode("");
      setConditionValue("");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the rule");
    }
  }

  async function remove(ruleId: string) {
    setError(null);
    try {
      await deleteAccessRule(tableId, ruleId);
      setRules((current) => current.filter((rule) => rule.id !== ruleId));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to delete the rule");
    }
  }

  function describe(rule: AccessRule): string {
    if (rule.rowCondition === "OPENED_FOR_ME") {
      return " when opened for them";
    }
    if (rule.rowCondition === "ASSIGNMENT_GROUP") {
      return " when the assignment group is one of their groups";
    }
    if (rule.rowCondition === "PUBLISHED") {
      return " when Published is Yes";
    }
    if (rule.conditions && rule.conditions.length > 0) {
      return " when " + rule.conditions.map((condition) => {
        const label = fields.find((field) => field.name === condition.field)?.label ?? condition.field;
        return needsValue(condition.operator as Operator)
          ? `${label} ${condition.operator} ${condition.value}`
          : `${label} ${condition.operator}`;
      }).join(" and ");
    }
    return "";
  }

  return (
    <section className="panel mb-4">
      <h2 className="h5">Access rules</h2>
      <p className="text-secondary">Rules are checked table, then field, then row. A deny wins at each level. No table allow means refused, except an admin when nothing matches. Row limits use the same conditions as list filters and apply in the query.</p>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <ul className="mb-3">
        {rules.map((rule) => (
          <li key={rule.id} className="d-flex justify-content-between gap-2 mb-1">
            <span>
              {rule.decision} {rule.operation.toLowerCase()} for {rule.subjectKind === "ROLE" ? rule.roleName : rule.groupName}
              {rule.fieldName ? ` on ${rule.fieldName}` : ""}
              {describe(rule)}
            </span>
            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => remove(rule.id)}>Remove</button>
          </li>
        ))}
      </ul>
      <form className="row g-2" onSubmit={onSubmit}>
        <div className="col-md-2">
          <select className="form-select" value={operation} onChange={(event) => setOperation(event.target.value as AccessRule["operation"])}>
            {operations.map((item) => <option key={item} value={item}>{item}</option>)}
          </select>
        </div>
        <div className="col-md-2">
          <select className="form-select" value={decision} onChange={(event) => setDecision(event.target.value as AccessRule["decision"])}>
            <option value="ALLOW">Allow</option>
            <option value="DENY">Deny</option>
          </select>
        </div>
        <div className="col-md-2">
          <select className="form-select" value={subjectKind} onChange={(event) => setSubjectKind(event.target.value as AccessRule["subjectKind"])}>
            <option value="ROLE">Role</option>
            <option value="GROUP">Group</option>
          </select>
        </div>
        <div className="col-md-2">
          {subjectKind === "ROLE" ? (
            <select className="form-select" value={roleName} onChange={(event) => setRoleName(event.target.value)}>
              {roles.map((role) => <option key={role.code} value={role.code}>{role.name}</option>)}
            </select>
          ) : (
            <select className="form-select" value={groupId} onChange={(event) => setGroupId(event.target.value)}>
              {groups.map((group) => <option key={group.id} value={group.id}>{group.name}</option>)}
            </select>
          )}
        </div>
        <div className="col-md-2">
          <select className="form-select" value={fieldName} onChange={(event) => setFieldName(event.target.value)} disabled={rowMode !== ""}>
            <option value="">Whole table</option>
            {fields.map((field) => <option key={field.name} value={field.name}>{field.label}</option>)}
          </select>
        </div>
        <div className="col-md-2">
          <select
            className="form-select"
            value={rowMode}
            disabled={fieldName !== ""}
            onChange={(event) => {
              const next = event.target.value as RowMode;
              setRowMode(next);
              if (next === "CUSTOM" && filterable[0]) {
                setConditionField(filterable[0].name);
                setConditionOperator(operatorsFor(filterable[0])[0]);
              }
            }}
          >
            <option value="">Any row</option>
            <option value="OPENED_FOR_ME">Opened for them</option>
            <option value="ASSIGNMENT_GROUP">Their assignment group</option>
            <option value="PUBLISHED">Published is Yes</option>
            <option value="CUSTOM">Field condition…</option>
          </select>
        </div>
        {rowMode === "CUSTOM" ? (
          <>
            <div className="col-md-3">
              <select
                className="form-select"
                value={conditionField}
                onChange={(event) => {
                  const name = event.target.value;
                  setConditionField(name);
                  const field = filterable.find((item) => item.name === name);
                  if (field) {
                    setConditionOperator(operatorsFor(field)[0]);
                  }
                }}
              >
                {filterable.map((field) => <option key={field.name} value={field.name}>{field.label}</option>)}
              </select>
            </div>
            <div className="col-md-3">
              <select className="form-select" value={conditionOperator} onChange={(event) => setConditionOperator(event.target.value as Operator)}>
                {(conditionFieldDef ? operatorsFor(conditionFieldDef) : ["is"]).map((operator) => (
                  <option key={operator} value={operator}>{operator}</option>
                ))}
              </select>
            </div>
            {needsValue(conditionOperator) ? (
              <div className="col-md-3">
                <input className="form-control" value={conditionValue} onChange={(event) => setConditionValue(event.target.value)} placeholder="Value" />
              </div>
            ) : null}
          </>
        ) : null}
        <div className="col-12">
          <button className="btn btn-accent" type="submit">Add rule</button>
        </div>
      </form>
    </section>
  );
}
