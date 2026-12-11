import { useState } from "react";
import type { FormEvent } from "react";
import { createImportSet, runImport, saveImportMap, stageImportRows } from "../api";
import type { ImportResult } from "../api";

type FieldChoice = {
  name: string;
  label: string;
};

export function ImportRows({
  tableId,
  tableLabel,
  fields,
  onLoaded,
  onClose,
}: {
  tableId: string;
  tableLabel: string;
  fields: FieldChoice[];
  onLoaded: () => void;
  onClose?: () => void;
}) {
  const [text, setText] = useState("Name,Weight\nAda,12");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [results, setResults] = useState<ImportResult[]>([]);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setResults([]);
    let rows: Array<Record<string, string>>;
    try {
      rows = parseRows(text);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Add a header row and at least one record");
      return;
    }
    const headers = Object.keys(rows[0]);
    const columns = headers.flatMap((header) => {
      const field = fields.find(
        (item) => item.label.toLowerCase() === header.toLowerCase() || item.name.toLowerCase() === header.toLowerCase(),
      );
      return field ? [{ source: header, target: field.name }] : [];
    });
    if (columns.length === 0) {
      setError("Match a column to a field on this table");
      return;
    }
    setBusy(true);
    try {
      const created = await createImportSet(`${tableLabel} import`, tableId);
      await stageImportRows(created.id, rows);
      await saveImportMap(created.id, columns);
      const finished = await runImport(created.id);
      setResults(finished.results);
      if (finished.results.some((result) => result.status === "LOADED")) {
        onLoaded();
      }
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to import the rows");
    } finally {
      setBusy(false);
    }
  }

  const loaded = results.filter((result) => result.status === "LOADED").length;
  const failed = results.filter((result) => result.status === "FAILED");

  return (
    <form className="sn-import-panel" onSubmit={onSubmit} aria-label="Import rows">
      <div className="sn-import-head">
        <div>
          <h2 className="h6 mb-1">Import rows</h2>
          <p className="text-secondary mb-0">First line = column names. Matching field labels are mapped automatically.</p>
        </div>
        {onClose ? (
          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={onClose}>
            Close
          </button>
        ) : null}
      </div>
      <textarea
        className="form-control"
        rows={4}
        value={text}
        onChange={(event) => setText(event.target.value)}
        aria-label="CSV rows to import"
      />
      {error ? <div className="alert alert-danger mt-2 mb-0">{error}</div> : null}
      {results.length > 0 ? (
        <div className="mt-2">
          <p className="mb-1">Loaded {loaded} {loaded === 1 ? "row" : "rows"}.</p>
          {failed.length > 0 ? (
            <ul className="mb-0">
              {failed.map((result) => (
                <li key={result.rowId}>{result.message}</li>
              ))}
            </ul>
          ) : null}
        </div>
      ) : null}
      <button className="btn btn-accent btn-sm mt-2" type="submit" disabled={busy}>
        {busy ? "Importing…" : "Import"}
      </button>
    </form>
  );
}

function parseRows(text: string): Array<Record<string, string>> {
  const lines = text.split(/\r?\n/).map((line) => line.trim()).filter((line) => line.length > 0);
  if (lines.length < 2) {
    throw new Error("Add a header row and at least one record");
  }
  const headers = lines[0].split(",").map((cell) => cell.trim());
  if (headers.every((header) => header.length === 0)) {
    throw new Error("Add a header row and at least one record");
  }
  return lines.slice(1).map((line) => {
    const cells = line.split(",");
    const row: Record<string, string> = {};
    headers.forEach((header, index) => {
      if (header) {
        row[header] = (cells[index] ?? "").trim();
      }
    });
    return row;
  });
}
