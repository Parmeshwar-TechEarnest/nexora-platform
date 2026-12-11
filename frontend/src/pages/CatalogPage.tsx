import { useEffect, useState } from "react";
import { fetchCatalogs } from "../api";
import type { CatalogItemSummary, ServiceCatalog } from "../api";
import { AppShell } from "../components/AppShell";
import { CatalogItemForm } from "../components/CatalogItemForm";

export function CatalogPage() {
  const [catalogs, setCatalogs] = useState<ServiceCatalog[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [item, setItem] = useState<CatalogItemSummary | null>(null);

  useEffect(() => {
    fetchCatalogs()
      .then(setCatalogs)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load the catalog"));
  }, []);

  return (
    <AppShell>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Self-Service</p>
          <h1>Service Catalog</h1>
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {catalogs && catalogs.every((catalog) => catalog.items.length === 0) ? (
        <section className="empty-panel">
          <h2 className="h5">No catalog items</h2>
          <p className="mb-0 text-secondary">An installed application has not published a catalog item.</p>
        </section>
      ) : null}
      {item ? (
        <CatalogItemForm key={item.id} item={item} backLabel="All items" onBack={() => setItem(null)} />
      ) : (
        catalogs?.map((catalog) => (
          <section className="panel" key={catalog.id}>
            <h2 className="h5">{catalog.name}</h2>
            <ul className="mb-0">
              {catalog.items.map((entry) => (
                <li key={entry.id}>
                  <button className="btn btn-link p-0" type="button" onClick={() => setItem(entry)}>
                    {entry.name}
                  </button>
                </li>
              ))}
            </ul>
          </section>
        ))
      )}
    </AppShell>
  );
}
