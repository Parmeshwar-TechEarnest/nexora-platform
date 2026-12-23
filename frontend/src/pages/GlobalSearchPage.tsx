import { useState } from "react";
import { Link } from "react-router-dom";
import { globalSearch } from "../api";
import type { GlobalSearchResult } from "../api";
import { AppShell } from "../components/AppShell";

export function GlobalSearchPage() {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<GlobalSearchResult[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function handleSearch() {
    if (!query.trim()) return;
    setBusy(true);
    setError(null);
    try {
      setResults(await globalSearch(query.trim()));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Search failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Global Search &amp; Search Sources</h1>
        <p className="text-secondary small mb-0">Unified search across tables, records, and knowledge articles.</p>
      </div>
      <section className="panel">
        <div className="d-flex gap-2 mb-3">
          <input
            className="form-control form-control-sm"
            placeholder="Search across tables, records, and knowledge..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") void handleSearch();
            }}
          />
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !query.trim()} onClick={() => void handleSearch()}>
            Search
          </button>
        </div>
        <div className="list-group">
          {results.map((r, i) => (
            <Link key={`${r.source}-${i}`} to={r.path} className="list-group-item list-group-item-action small">
              <div className="d-flex justify-content-between">
                <strong>{r.title}</strong>
                <span className="badge text-bg-light">{r.source}</span>
              </div>
              {r.subtitle ? <div className="text-secondary">{r.subtitle}</div> : null}
            </Link>
          ))}
          {results.length === 0 ? <div className="text-secondary small">Enter a keyword and press Search.</div> : null}
        </div>
      </section>
    </AppShell>
  );
}
