import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { submitCatalogOrderGuide } from "../api";
import type { CatalogOrderGuide, CatalogOrderGuideSubmitResult } from "../api";

type Props = {
  guide: CatalogOrderGuide;
  backLabel: string;
  onBack: () => void;
};

export function OrderGuideForm({ guide, backLabel, onBack }: Props) {
  const [answers, setAnswers] = useState<Record<string, string>>(
    () => Object.fromEntries(guide.sharedVariables.map((question) => [question.label, question.type === "BOOLEAN" ? "false" : ""])),
  );
  const [selected, setSelected] = useState<string[]>(() => guide.items.map((item) => item.id));
  const [comment, setComment] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<CatalogOrderGuideSubmitResult | null>(null);

  const allSelected = useMemo(
    () => guide.items.length > 0 && selected.length === guide.items.length,
    [guide.items, selected],
  );

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      setResult(await submitCatalogOrderGuide(guide.id, answers, comment, selected));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to submit the order guide");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="panel" onSubmit={onSubmit} data-order-guide="true">
      <button className="btn btn-link p-0 mb-2" type="button" onClick={onBack}>
        {backLabel}
      </button>
      <h2 className="h5">{guide.name}</h2>
      {guide.detail ? <p className="text-secondary">{guide.detail}</p> : null}
      {guide.sharedSetName ? <p className="text-secondary mb-2">Shared variables: {guide.sharedSetName}</p> : null}
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {result ? (
        <div className="alert alert-success" role="status" data-order-guide-result="true">
          Opened {result.requests.length} requests:{" "}
          {result.requests.map((entry) => entry.result.requestNumber).join(", ")}.
          {result.requests.map((entry) => entry.result.produced).filter(Boolean).map((produced) => (
            <span key={produced!.recordId}>
              {" "}
              <Link to={`/tables/${produced!.tableId}?open=${produced!.recordId}`}>
                Open {produced!.tableLabel} {produced!.number}
              </Link>
            </span>
          ))}
        </div>
      ) : null}

      <fieldset className="mb-3">
        <legend className="form-label">Items in this guide</legend>
        <div className="form-check mb-2">
          <input
            id="order-guide-all"
            className="form-check-input"
            type="checkbox"
            checked={allSelected}
            onChange={(event) => setSelected(event.target.checked ? guide.items.map((item) => item.id) : [])}
          />
          <label className="form-check-label" htmlFor="order-guide-all">Select all</label>
        </div>
        {guide.items.map((item) => (
          <div className="form-check" key={item.id}>
            <input
              id={`order-guide-item-${item.id}`}
              className="form-check-input"
              type="checkbox"
              checked={selected.includes(item.id)}
              onChange={(event) => {
                setSelected((current) => event.target.checked
                  ? [...current, item.id]
                  : current.filter((id) => id !== item.id));
              }}
            />
            <label className="form-check-label" htmlFor={`order-guide-item-${item.id}`}>
              {item.name}
              <span className="text-secondary"> · {item.catalogName}</span>
            </label>
          </div>
        ))}
      </fieldset>

      {guide.sharedVariables.map((question) => (
        <div className="mb-3" key={question.label} data-order-guide-variable={question.type}>
          {question.type === "BOOLEAN" ? (
            <div className="form-check">
              <input
                id={question.label}
                className="form-check-input"
                type="checkbox"
                checked={(answers[question.label] ?? "false") === "true"}
                onChange={(event) => setAnswers((current) => ({ ...current, [question.label]: event.target.checked ? "true" : "false" }))}
              />
              <label className="form-check-label" htmlFor={question.label}>
                {question.required ? <span className="sn-required" aria-hidden="true">*</span> : null}
                {question.label}
              </label>
            </div>
          ) : (
            <>
              <label className="form-label" htmlFor={question.label}>
                {question.required ? <span className="sn-required" aria-hidden="true">*</span> : null}
                {question.label}
              </label>
              {question.type === "CHOICE" ? (
                <select
                  id={question.label}
                  className="form-select"
                  value={answers[question.label] ?? ""}
                  onChange={(event) => setAnswers((current) => ({ ...current, [question.label]: event.target.value }))}
                  required={question.required}
                >
                  <option value="">-- None --</option>
                  {question.choices.map((choice) => (
                    <option key={choice} value={choice}>{choice}</option>
                  ))}
                </select>
              ) : (
                <input
                  id={question.label}
                  className="form-control"
                  type={question.type === "DATE" ? "date" : question.type === "NUMBER" ? "number" : "text"}
                  value={answers[question.label] ?? ""}
                  onChange={(event) => setAnswers((current) => ({ ...current, [question.label]: event.target.value }))}
                  required={question.required}
                />
              )}
            </>
          )}
        </div>
      ))}

      <div className="mb-3">
        <label className="form-label" htmlFor="order-guide-comment">Comments</label>
        <textarea id="order-guide-comment" className="form-control" value={comment} onChange={(event) => setComment(event.target.value)} />
      </div>
      <button className="btn btn-accent" type="submit" disabled={saving || selected.length === 0}>
        {saving ? "Submitting…" : `Submit ${selected.length} item${selected.length === 1 ? "" : "s"}`}
      </button>
    </form>
  );
}
