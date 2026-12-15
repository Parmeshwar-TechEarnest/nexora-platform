import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { fetchCatalogOrderGuides, fetchCatalogs } from "../api";
import type { CatalogItemSummary, CatalogOrderGuide, ServiceCatalog } from "../api";
import { AppShell } from "../components/AppShell";
import { CatalogItemForm } from "../components/CatalogItemForm";
import { OrderGuideForm } from "../components/OrderGuideForm";

export function CatalogPage() {
  const [params, setParams] = useSearchParams();
  const [catalogs, setCatalogs] = useState<ServiceCatalog[] | null>(null);
  const [guides, setGuides] = useState<CatalogOrderGuide[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [item, setItem] = useState<CatalogItemSummary | null>(null);
  const [guide, setGuide] = useState<CatalogOrderGuide | null>(null);
  const requestedItem = params.get("item");
  const requestedGuide = params.get("guide");

  useEffect(() => {
    Promise.all([fetchCatalogs(), fetchCatalogOrderGuides()])
      .then(([loaded, loadedGuides]) => {
        setCatalogs(loaded);
        setGuides(loadedGuides);
        if (requestedGuide) {
          const match = loadedGuides.find((entry) => entry.id === requestedGuide);
          if (match) {
            setGuide(match);
            setItem(null);
            return;
          }
        }
        if (!requestedItem) {
          return;
        }
        for (const catalog of loaded) {
          const match = catalog.items.find((entry) => entry.id === requestedItem);
          if (match) {
            setItem(match);
            setGuide(null);
            return;
          }
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load the catalog"));
  }, [requestedItem, requestedGuide]);

  function openItem(entry: CatalogItemSummary) {
    setGuide(null);
    setItem(entry);
    setParams({ item: entry.id });
  }

  function openGuide(entry: CatalogOrderGuide) {
    setItem(null);
    setGuide(entry);
    setParams({ guide: entry.id });
  }

  function close() {
    setItem(null);
    setGuide(null);
    setParams({});
  }

  return (
    <AppShell>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Self-Service</p>
          <h1>Service Catalog</h1>
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {catalogs && catalogs.every((catalog) => catalog.items.length === 0) && guides.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">No catalog items</h2>
          <p className="mb-0 text-secondary">An installed application has not published a catalog item.</p>
        </section>
      ) : null}
      {guide ? (
        <OrderGuideForm key={guide.id} guide={guide} backLabel="All items" onBack={close} />
      ) : item ? (
        <CatalogItemForm key={item.id} item={item} backLabel="All items" onBack={close} />
      ) : (
        <>
          {guides.length > 0 ? (
            <section className="panel" data-order-guides="true">
              <h2 className="h5">Order guides</h2>
              <ul className="mb-0">
                {guides.map((entry) => (
                  <li key={entry.id}>
                    <button className="btn btn-link p-0" type="button" onClick={() => openGuide(entry)}>
                      {entry.name}
                    </button>
                    <span className="text-secondary"> · {entry.items.length} items</span>
                  </li>
                ))}
              </ul>
            </section>
          ) : null}
          {catalogs?.map((catalog) => {
            const categories = catalog.categories ?? [];
            const categorized = categories
              .map((category) => ({
                category,
                items: catalog.items.filter((entry) => entry.categoryId === category.id),
              }))
              .filter((row) => row.items.length > 0);
            const uncategorized = catalog.items.filter((entry) => !entry.categoryId);
            if (catalog.items.length === 0) {
              return null;
            }
            return (
              <section className="panel" key={catalog.id} data-catalog-browse="true">
                <h2 className="h5">{catalog.name}</h2>
                {categorized.length > 0 ? (
                  categorized.map(({ category, items }) => (
                    <div key={category.id} className="mb-3" data-catalog-category={category.name}>
                      <h3 className="h6">{category.name}</h3>
                      {category.detail ? <p className="text-secondary small">{category.detail}</p> : null}
                      <ul className="mb-0">
                        {items.map((entry) => (
                          <li key={entry.id}>
                            <button className="btn btn-link p-0" type="button" onClick={() => openItem(entry)}>
                              {entry.name}
                            </button>
                            {entry.topic ? <span className="text-secondary"> · {entry.topic}</span> : null}
                          </li>
                        ))}
                      </ul>
                    </div>
                  ))
                ) : null}
                {uncategorized.length > 0 ? (
                  <ul className={categorized.length > 0 ? "mb-0" : "mb-0"}>
                    {uncategorized.map((entry) => (
                      <li key={entry.id}>
                        <button className="btn btn-link p-0" type="button" onClick={() => openItem(entry)}>
                          {entry.name}
                        </button>
                        {entry.topic ? <span className="text-secondary"> · {entry.topic}</span> : null}
                      </li>
                    ))}
                  </ul>
                ) : null}
              </section>
            );
          })}
        </>
      )}
    </AppShell>
  );
}
