import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { searchRecords } from "../api";

export type SearchModule = { label: string; section: string; to: string };

type Hit = { key: string; title: string; subtitle: string; to: string };

export function GlobalSearch({ modules }: { modules: SearchModule[] }) {
  const navigate = useNavigate();
  const [query, setQuery] = useState("");
  const [hits, setHits] = useState<Hit[]>([]);
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const needle = query.trim().toLowerCase();
    if (needle.length < 2) {
      setHits([]);
      setBusy(false);
      return;
    }
    let active = true;
    setBusy(true);
    const timer = window.setTimeout(async () => {
      const found: Hit[] = modules
        .filter((module) => `${module.section} ${module.label}`.toLowerCase().includes(needle))
        .slice(0, 5)
        .map((module) => ({ key: `module:${module.to}:${module.label}`, title: module.label, subtitle: `Navigator, ${module.section}`, to: module.to }));
      let records: Hit[] = [];
      try {
        const hits = await searchRecords(needle);
        records = hits.map((hit) => ({
          key: `record:${hit.recordId}`,
          title: `${hit.number} ${hit.shortDescription}`.trim(),
          subtitle: hit.tableLabel,
          to: `/tables/${hit.tableId}?open=${hit.recordId}`,
        }));
      } catch {
        records = [];
      }
      if (active) {
        setHits([...found, ...records].slice(0, 15));
        setBusy(false);
      }
    }, 250);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [query, modules]);

  function go(hit: Hit) {
    setOpen(false);
    setQuery("");
    navigate(hit.to);
  }

  return (
    <div
      className="sn-search"
      ref={box}
      onBlur={(event) => {
        if (!box.current?.contains(event.relatedTarget as Node | null)) {
          setOpen(false);
        }
      }}
    >
      <input
        className="sn-search-input"
        type="search"
        placeholder="Search"
        aria-label="Search records and modules"
        value={query}
        onFocus={() => setOpen(true)}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
        }}
        onKeyDown={(event) => {
          if (event.key === "Enter" && hits[0]) {
            go(hits[0]);
          }
          if (event.key === "Escape") {
            setOpen(false);
          }
        }}
      />
      {open && query.trim().length >= 2 ? (
        <div className="sn-search-results" role="listbox">
          {busy && hits.length === 0 ? <p>Searching…</p> : null}
          {!busy && hits.length === 0 ? <p>No results for “{query.trim()}”</p> : null}
          {hits.map((hit) => (
            <button key={hit.key} type="button" role="option" aria-selected={false} onClick={() => go(hit)}>
              <span>{hit.title}</span>
              <small>{hit.subtitle}</small>
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}
