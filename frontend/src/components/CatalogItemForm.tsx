import { useState } from "react";
import type { FormEvent } from "react";
import { submitCatalogItem } from "../api";
import type { CatalogItemSummary, CatalogSubmitResult } from "../api";

type Props = {
  item: CatalogItemSummary;
  backLabel: string;
  onBack: () => void;
};

export function CatalogItemForm({ item, backLabel, onBack }: Props) {
  const [answers, setAnswers] = useState<Record<string, string>>(
    () => Object.fromEntries(item.questions.map((question) => [question.label, question.type === "BOOLEAN" ? "false" : ""])),
  );
  const [comment, setComment] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<CatalogSubmitResult | null>(null);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      setResult(await submitCatalogItem(item.id, answers, comment));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to submit the request");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="panel" onSubmit={onSubmit}>
      <button className="btn btn-link p-0 mb-2" type="button" onClick={onBack}>
        {backLabel}
      </button>
      <h2 className="h5">{item.name}</h2>
      {item.detail ? <p className="text-secondary">{item.detail}</p> : null}
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {result ? (
        <div className="alert alert-success" role="status">
          Request {result.requestNumber} is open. Fulfillment {result.fulfillment.map((task) => task.number).join(", ")}.
        </div>
      ) : null}
      {item.questions.map((question) => (
        <div className="mb-3" key={question.label}>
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
        </div>
      ))}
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
