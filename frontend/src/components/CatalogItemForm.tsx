import { useEffect, useMemo, useRef, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { fetchAssignees, fetchCatalogClientScripts, fetchCatalogUiPolicies, submitCatalogItem } from "../api";
import type { Assignee, CatalogItemSummary, CatalogSubmitResult, ClientScript, UiPolicy, UiPolicyCondition } from "../api";
import { runOnChange, runOnLoad, runOnSubmit } from "../clientScripts";
import type { GFormApi } from "../clientScripts";

type Props = {
  item: CatalogItemSummary;
  backLabel: string;
  onBack: () => void;
};

type ScriptUi = Record<string, { display?: boolean; mandatory?: boolean; readOnly?: boolean }>;

export function CatalogItemForm({ item, backLabel, onBack }: Props) {
  const [answers, setAnswers] = useState<Record<string, string>>(
    () => Object.fromEntries(item.questions.map((question) => [question.label, question.type === "BOOLEAN" ? "false" : ""])),
  );
  const [comment, setComment] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<CatalogSubmitResult | null>(null);
  const [people, setPeople] = useState<Assignee[]>([]);
  const [policies, setPolicies] = useState<UiPolicy[]>([]);
  const [clientScripts, setClientScripts] = useState<ClientScript[]>([]);
  const [scriptUi, setScriptUi] = useState<ScriptUi>({});
  const answersRef = useRef(answers);
  answersRef.current = answers;

  const needsPeople = item.questions.some(
    (question) => question.type === "REFERENCE" && (!question.referenceTable || question.referenceTable.toLowerCase() === "person"),
  );

  useEffect(() => {
    if (!needsPeople) {
      return;
    }
    fetchAssignees().then(setPeople).catch(() => setPeople([]));
  }, [needsPeople]);

  useEffect(() => {
    Promise.all([fetchCatalogUiPolicies(item.id), fetchCatalogClientScripts(item.id)])
      .then(([loadedPolicies, loadedScripts]) => {
        setPolicies(loadedPolicies);
        setClientScripts(loadedScripts);
      })
      .catch(() => {
        setPolicies([]);
        setClientScripts([]);
      });
  }, [item.id]);

  const gForm: GFormApi = useMemo(() => ({
    getValue(field: string) {
      return answersRef.current[field] ?? "";
    },
    setValue(field: string, value: string) {
      setAnswers((current) => ({ ...current, [field]: value }));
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
      return true;
    },
  }), []);

  useEffect(() => {
    if (clientScripts.length === 0) {
      return;
    }
    const problem = runOnLoad(clientScripts, gForm);
    if (problem) {
      setError(problem);
    }
  }, [clientScripts, gForm]);

  function policyConditionsOf(policy: UiPolicy): UiPolicyCondition[] {
    if (policy.conditions && policy.conditions.length > 0) {
      return policy.conditions;
    }
    return [{ field: policy.whenField, operator: "is", value: policy.whenValue }];
  }

  function policyMatches(policy: UiPolicy): boolean {
    return policyConditionsOf(policy).every((condition) => (answers[condition.field] ?? "").trim() === condition.value);
  }

  function matchingPolicies(label: string, effect: UiPolicy["effect"]): UiPolicy[] {
    return policies.filter((policy) => policyMatches(policy) && policy.thenField === label && policy.effect === effect);
  }

  function variableHidden(label: string): boolean {
    if (matchingPolicies(label, "HIDE").length > 0) {
      return true;
    }
    return scriptUi[label]?.display === false;
  }

  function variableRequired(label: string): boolean {
    if (variableHidden(label)) {
      return false;
    }
    const question = item.questions.find((entry) => entry.label === label);
    return Boolean(question?.required)
      || matchingPolicies(label, "REQUIRE").length > 0
      || scriptUi[label]?.mandatory === true;
  }

  function variableReadOnly(label: string): boolean {
    if (variableHidden(label)) {
      return false;
    }
    if (matchingPolicies(label, "READ_ONLY").length > 0) {
      return true;
    }
    return scriptUi[label]?.readOnly === true;
  }

  function updateAnswer(label: string, value: string) {
    setAnswers((current) => ({ ...current, [label]: value }));
    answersRef.current = { ...answersRef.current, [label]: value };
    const problem = runOnChange(clientScripts, label, gForm);
    if (problem) {
      setError(problem);
    }
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    const scriptProblem = runOnSubmit(clientScripts, gForm);
    if (scriptProblem) {
      setError(scriptProblem);
      setSaving(false);
      return;
    }
    for (const question of item.questions) {
      if (variableHidden(question.label)) {
        continue;
      }
      if (variableRequired(question.label) && !(answers[question.label] ?? "").trim()) {
        setError(`${question.label} is required`);
        setSaving(false);
        return;
      }
    }
    const payload = Object.fromEntries(
      Object.entries(answers).filter(([label]) => !variableHidden(label)),
    );
    try {
      setResult(await submitCatalogItem(item.id, payload, comment));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to submit the request");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="panel" onSubmit={onSubmit} data-catalog-variables="true">
      <button className="btn btn-link p-0 mb-2" type="button" onClick={onBack}>
        {backLabel}
      </button>
      <h2 className="h5">{item.name}</h2>
      {item.detail ? <p className="text-secondary">{item.detail}</p> : null}
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {result ? (
        <div className="alert alert-success" role="status" data-catalog-submit-result="true">
          Request {result.requestNumber} is open
          {result.fulfillment.length > 0 ? `. Fulfillment ${result.fulfillment.map((task) => task.number).join(", ")}` : ""}.
          {result.produced ? (
            <>
              {" "}
              <Link to={`/tables/${result.produced.tableId}?open=${result.produced.recordId}`} data-catalog-produced="true">
                Open {result.produced.tableLabel} {result.produced.number}
              </Link>
            </>
          ) : null}
        </div>
      ) : null}
      {item.questions.map((question) => {
        if (variableHidden(question.label)) {
          return null;
        }
        const mandatory = variableRequired(question.label);
        const locked = variableReadOnly(question.label);
        return (
          <div
            className="mb-3"
            key={question.label}
            data-catalog-variable={question.type}
            data-catalog-variable-label={question.label}
            data-mandatory={mandatory ? "true" : "false"}
            data-readonly={locked ? "true" : "false"}
          >
            {question.type === "BOOLEAN" ? (
              <div className="form-check">
                <input
                  id={question.label}
                  className="form-check-input"
                  type="checkbox"
                  checked={(answers[question.label] ?? "false") === "true"}
                  disabled={locked}
                  onChange={(event) => updateAnswer(question.label, event.target.checked ? "true" : "false")}
                />
                <label className="form-check-label" htmlFor={question.label}>
                  {mandatory ? <span className="sn-required" aria-hidden="true">*</span> : null}
                  {question.label}
                </label>
              </div>
            ) : (
              <>
                <label className="form-label" htmlFor={question.label}>
                  {mandatory ? <span className="sn-required" aria-hidden="true">*</span> : null}
                  {question.label}
                </label>
                {question.type === "CHOICE" ? (
                  <select
                    id={question.label}
                    className="form-select"
                    value={answers[question.label] ?? ""}
                    disabled={locked}
                    onChange={(event) => updateAnswer(question.label, event.target.value)}
                    required={mandatory}
                  >
                    <option value="">-- None --</option>
                    {question.choices.map((choice) => (
                      <option key={choice} value={choice}>{choice}</option>
                    ))}
                  </select>
                ) : question.type === "REFERENCE" && (!question.referenceTable || question.referenceTable.toLowerCase() === "person") ? (
                  <select
                    id={question.label}
                    className="form-select"
                    value={answers[question.label] ?? ""}
                    disabled={locked}
                    onChange={(event) => updateAnswer(question.label, event.target.value)}
                    required={mandatory}
                  >
                    <option value="">-- None --</option>
                    {people.map((person) => (
                      <option key={person.id} value={person.id}>{person.displayName || person.username}</option>
                    ))}
                  </select>
                ) : (
                  <input
                    id={question.label}
                    className="form-control"
                    type={question.type === "DATE" ? "date" : question.type === "NUMBER" ? "number" : "text"}
                    value={answers[question.label] ?? ""}
                    disabled={locked}
                    onChange={(event) => updateAnswer(question.label, event.target.value)}
                    required={mandatory}
                  />
                )}
              </>
            )}
          </div>
        );
      })}
      <div className="mb-3">
        <label className="form-label" htmlFor="catalog-comment">Comments</label>
        <textarea id="catalog-comment" className="form-control" value={comment} onChange={(event) => setComment(event.target.value)} />
      </div>
      <button className="btn btn-accent" type="submit" disabled={saving}>
        {saving ? "Submitting…" : "Submit"}
      </button>
    </form>
  );
}
