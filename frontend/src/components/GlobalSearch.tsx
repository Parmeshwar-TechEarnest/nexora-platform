import { useEffect, useMemo, useRef, useState } from "react";
import type { KeyboardEvent } from "react";
import { useNavigate } from "react-router-dom";
import { searchRecords } from "../api";

export type SearchModule = { label: string; section: string; to: string };

type Hit = {
  key: string;
  kind: "MODULE" | "RECORD" | "KNOWLEDGE" | "CATALOG";
  title: string;
  subtitle: string;
  to: string;
};

const KIND_LABEL: Record<Hit["kind"], string> = {
  MODULE: "Navigator",
  RECORD: "Records",
  KNOWLEDGE: "Knowledge",
  CATALOG: "Catalog",
};

function kindOrder(kind: Hit["kind"]): number {
  switch (kind) {
    case "MODULE":
      return 0;
    case "CATALOG":
      return 1;
    case "KNOWLEDGE":
      return 2;
    default:
      return 3;
  }
}

export function GlobalSearch({ modules }: { modules: SearchModule[] }) {
  const navigate = useNavigate();
  const [query, setQuery] = useState("");
  const [hits, setHits] = useState<Hit[]>([]);
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [activeIndex, setActiveIndex] = useState(0);
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const needle = query.trim().toLowerCase();
    if (needle.length < 2) {
      setHits([]);
      setBusy(false);
      setActiveIndex(0);
      return;
    }
    let active = true;
    setBusy(true);
    const timer = window.setTimeout(async () => {
      const found: Hit[] = modules
        .filter((module) => `${module.section} ${module.label}`.toLowerCase().includes(needle))
        .slice(0, 5)
        .map((module) => ({
          key: `module:${module.to}:${module.label}`,
          kind: "MODULE" as const,
          title: module.label,
          subtitle: module.section,
          to: module.to,
        }));
      let remote: Hit[] = [];
      try {
        const results = await searchRecords(needle);
        remote = results.map((hit) => {
          const kind = hit.kind === "KNOWLEDGE" || hit.kind === "CATALOG" ? hit.kind : "RECORD";
          const title = hit.kind === "CATALOG"
            ? hit.shortDescription
            : `${hit.number} ${hit.shortDescription}`.trim();
          const subtitle = hit.kind === "CATALOG"
            ? `Catalog · ${hit.tableLabel}`
            : hit.kind === "KNOWLEDGE"
              ? `Knowledge · ${hit.tableLabel}`
              : hit.tableLabel;
          const to = hit.href
            || (hit.tableId && hit.recordId ? `/tables/${hit.tableId}?open=${hit.recordId}` : "/catalog");
          return {
            key: `${kind}:${hit.recordId ?? hit.href}:${title}`,
            kind,
            title: title || "Result",
            subtitle,
            to,
          };
        });
      } catch {
        remote = [];
      }
      if (active) {
        const merged = [...found, ...remote]
          .sort((left, right) => kindOrder(left.kind) - kindOrder(right.kind))
          .slice(0, 18);
        setHits(merged);
        setActiveIndex(0);
        setBusy(false);
      }
    }, 250);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [query, modules]);

  const groups = useMemo(() => {
    const order: Hit["kind"][] = ["MODULE", "CATALOG", "KNOWLEDGE", "RECORD"];
    return order
      .map((kind) => ({ kind, items: hits.filter((hit) => hit.kind === kind) }))
      .filter((group) => group.items.length > 0);
  }, [hits]);

  function go(hit: Hit) {
    setOpen(false);
    setQuery("");
    setHits([]);
    navigate(hit.to);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      setOpen(false);
      return;
    }
    if (!open || hits.length === 0) {
      return;
    }
    if (event.key === "ArrowDown") {
      event.preventDefault();
      setActiveIndex((index) => (index + 1) % hits.length);
      return;
    }
    if (event.key === "ArrowUp") {
      event.preventDefault();
      setActiveIndex((index) => (index - 1 + hits.length) % hits.length);
      return;
    }
    if (event.key === "Enter") {
      event.preventDefault();
      const hit = hits[activeIndex] ?? hits[0];
      if (hit) {
        go(hit);
      }
    }
  }

  let flatIndex = -1;

  return (
    <div
      className="sn-search"
      ref={box}
      data-global-search="true"
      onBlur={(event) => {
        if (!box.current?.contains(event.relatedTarget as Node | null)) {
          setOpen(false);
        }
      }}
    >
      <input
        className="sn-search-input"
        type="search"
        placeholder="Search records, knowledge, catalog"
        aria-label="Search records, knowledge, and catalog"
        aria-autocomplete="list"
        aria-expanded={open && query.trim().length >= 2}
        aria-controls="global-search-results"
        value={query}
        onFocus={() => setOpen(true)}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
        }}
        onKeyDown={onKeyDown}
      />
      {open && query.trim().length >= 2 ? (
        <div className="sn-search-results" id="global-search-results" role="listbox" data-search-open="true">
          {busy && hits.length === 0 ? <p>Searching…</p> : null}
          {!busy && hits.length === 0 ? <p>No results for “{query.trim()}”</p> : null}
          {groups.map((group) => (
            <div key={group.kind} className="sn-search-group" data-search-group={group.kind}>
              <p className="sn-search-group-label">{KIND_LABEL[group.kind]}</p>
              {group.items.map((hit) => {
                flatIndex += 1;
                const index = flatIndex;
                return (
                  <button
                    key={hit.key}
                    type="button"
                    role="option"
                    aria-selected={index === activeIndex}
                    className={index === activeIndex ? "is-active" : undefined}
                    data-search-kind={hit.kind}
                    onMouseEnter={() => setActiveIndex(index)}
                    onClick={() => go(hit)}
                  >
                    <span>{hit.title}</span>
                    <small>{hit.subtitle}</small>
                  </button>
                );
              })}
            </div>
          ))}
        </div>
      ) : null}
    </div>
  );
}
