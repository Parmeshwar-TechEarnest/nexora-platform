import { useEffect, useMemo, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import {
  fetchCatalogAdmin,
  fetchDirectoryRoles,
  fetchGroups,
  saveCatalogCategories,
  saveCatalogItemAvailability,
  saveCatalogItemMeta,
} from "../api";
import type {
  CatalogAdminCatalog,
  CatalogAdminItem,
  CatalogAvailabilityRule,
  CatalogCategory,
  DirectoryRole,
  Group,
} from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function CatalogStudioPage() {
  const { user } = useAuth();
  const [catalogs, setCatalogs] = useState<CatalogAdminCatalog[]>([]);
  const [selectedCatalogId, setSelectedCatalogId] = useState<string>("");
  const [selectedItemId, setSelectedItemId] = useState<string>("");
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [categoryDrafts, setCategoryDrafts] = useState<Array<CatalogCategory & { key: string }>>([]);
  const [newCategoryName, setNewCategoryName] = useState("");
  const [metaName, setMetaName] = useState("");
  const [metaDetail, setMetaDetail] = useState("");
  const [metaTopic, setMetaTopic] = useState("");
  const [metaCategoryId, setMetaCategoryId] = useState("");
  const [availability, setAvailability] = useState<CatalogAvailabilityRule[]>([]);
  const [ruleKind, setRuleKind] = useState<"ROLE" | "GROUP">("ROLE");
  const [ruleRole, setRuleRole] = useState("EMPLOYEE");
  const [ruleGroupId, setRuleGroupId] = useState("");

  const selectedCatalog = useMemo(
    () => catalogs.find((catalog) => catalog.id === selectedCatalogId) ?? null,
    [catalogs, selectedCatalogId],
  );
  const selectedItem = useMemo(
    () => selectedCatalog?.items.find((item) => item.id === selectedItemId) ?? null,
    [selectedCatalog, selectedItemId],
  );

  function applyAdmin(next: CatalogAdminResponseLike) {
    const rows = next.catalogs ?? [];
    setCatalogs(rows);
    const catalogId = selectedCatalogId && rows.some((row) => row.id === selectedCatalogId)
      ? selectedCatalogId
      : rows[0]?.id ?? "";
    setSelectedCatalogId(catalogId);
    const catalog = rows.find((row) => row.id === catalogId) ?? null;
    setCategoryDrafts((catalog?.categories ?? []).map((category) => ({ ...category, key: category.id })));
    const itemId = selectedItemId && catalog?.items.some((item) => item.id === selectedItemId)
      ? selectedItemId
      : catalog?.items[0]?.id ?? "";
    setSelectedItemId(itemId);
    const item = catalog?.items.find((entry) => entry.id === itemId) ?? null;
    loadItemForm(item);
  }

  function loadItemForm(item: CatalogAdminItem | null) {
    setMetaName(item?.name ?? "");
    setMetaDetail(item?.detail ?? "");
    setMetaTopic(item?.topic ?? "");
    setMetaCategoryId(item?.categoryId ?? "");
    setAvailability(item?.availability ?? []);
  }

  function reload() {
    return fetchCatalogAdmin()
      .then((loaded) => applyAdmin(loaded))
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load catalog admin"));
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchCatalogAdmin(), fetchDirectoryRoles(), fetchGroups()])
      .then(([admin, loadedRoles, loadedGroups]) => {
        applyAdmin(admin);
        setRoles(loadedRoles);
        setGroups(loadedGroups);
        if (loadedRoles[0]?.code) {
          setRuleRole(loadedRoles[0].code);
        }
        if (loadedGroups[0]?.id) {
          setRuleGroupId(loadedGroups[0].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load catalog admin"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  useEffect(() => {
    if (!selectedCatalog) {
      setCategoryDrafts([]);
      return;
    }
    setCategoryDrafts(selectedCatalog.categories.map((category) => ({ ...category, key: category.id })));
    const item = selectedCatalog.items.find((entry) => entry.id === selectedItemId) ?? selectedCatalog.items[0] ?? null;
    setSelectedItemId(item?.id ?? "");
    loadItemForm(item);
  }, [selectedCatalogId]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function persistCategories() {
    if (!selectedCatalog) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveCatalogCategories(
        selectedCatalog.id,
        categoryDrafts.map((category, index) => ({
          id: category.id.startsWith("new-") ? undefined : category.id,
          name: category.name,
          detail: category.detail,
          position: index + 1,
        })),
      );
      setCatalogs((current) => current.map((catalog) => (catalog.id === saved.id ? saved : catalog)));
      setCategoryDrafts(saved.categories.map((category) => ({ ...category, key: category.id })));
      setMessage("Categories saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save categories");
    } finally {
      setBusy(false);
    }
  }

  async function persistMeta() {
    if (!selectedItem) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveCatalogItemMeta(selectedItem.id, {
        name: metaName,
        detail: metaDetail,
        topic: metaTopic || null,
        categoryId: metaCategoryId || null,
      });
      patchItem(saved);
      setMessage("Item details saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save item");
    } finally {
      setBusy(false);
    }
  }

  async function persistAvailability() {
    if (!selectedItem) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveCatalogItemAvailability(
        selectedItem.id,
        availability.map((rule) => ({
          subjectKind: rule.subjectKind,
          role: rule.role ?? undefined,
          groupId: rule.groupId ?? undefined,
        })),
      );
      patchItem(saved);
      setMessage(availability.length === 0 ? "Item available to everyone" : "Availability saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save availability");
    } finally {
      setBusy(false);
    }
  }

  function patchItem(saved: CatalogAdminItem) {
    setCatalogs((current) => current.map((catalog) => ({
      ...catalog,
      items: catalog.items.map((item) => (item.id === saved.id ? saved : item)),
    })));
    loadItemForm(saved);
  }

  return (
    <AppShell workspace="studio">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Developer Studio</p>
          <h1 className="h2 mb-1">Service Catalog</h1>
          <p className="text-secondary mb-0">Categories, topics, and who can see each item — without editing raw tables.</p>
        </div>
        <Link className="btn btn-outline-secondary btn-sm" to="/studio">Studio home</Link>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {message ? <div className="alert alert-success" role="status">{message}</div> : null}
      {catalogs.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">No catalogs yet</h2>
          <p className="mb-0 text-secondary">Install a product that publishes catalog items, then manage them here.</p>
        </section>
      ) : (
        <div className="d-flex flex-wrap gap-3">
          <section className="panel" style={{ minWidth: 220, flex: "0 0 240px" }}>
            <h2 className="h5">Catalogs</h2>
            <ul className="mb-0 list-unstyled">
              {catalogs.map((catalog) => (
                <li key={catalog.id}>
                  <button
                    className={`btn btn-link p-0 ${catalog.id === selectedCatalogId ? "fw-semibold" : ""}`}
                    type="button"
                    onClick={() => setSelectedCatalogId(catalog.id)}
                  >
                    {catalog.name}
                  </button>
                  <div className="text-secondary small">{catalog.applicationCode}</div>
                </li>
              ))}
            </ul>
          </section>
          {selectedCatalog ? (
            <section className="panel" style={{ flex: "1 1 320px", minWidth: 280 }} data-catalog-studio-categories="true">
              <h2 className="h5">Categories</h2>
              <p className="text-secondary">Group items under this catalog. Removing a category clears it from items.</p>
              {categoryDrafts.map((category) => (
                <div className="mb-2 d-flex gap-2 align-items-start" key={category.key}>
                  <input
                    className="form-control form-control-sm"
                    value={category.name}
                    aria-label="Category name"
                    onChange={(event) => setCategoryDrafts((current) => current.map((row) => (
                      row.key === category.key ? { ...row, name: event.target.value } : row
                    )))}
                  />
                  <button
                    className="btn btn-outline-secondary btn-sm"
                    type="button"
                    onClick={() => setCategoryDrafts((current) => current.filter((row) => row.key !== category.key))}
                  >
                    Remove
                  </button>
                </div>
              ))}
              <div className="d-flex gap-2 mb-2">
                <input
                  className="form-control form-control-sm"
                  placeholder="New category"
                  value={newCategoryName}
                  onChange={(event) => setNewCategoryName(event.target.value)}
                />
                <button
                  className="btn btn-outline-secondary btn-sm"
                  type="button"
                  onClick={() => {
                    const name = newCategoryName.trim();
                    if (!name) {
                      return;
                    }
                    setCategoryDrafts((current) => [
                      ...current,
                      {
                        key: `new-${Date.now()}`,
                        id: `new-${Date.now()}`,
                        name,
                        detail: "",
                        position: current.length + 1,
                      },
                    ]);
                    setNewCategoryName("");
                  }}
                >
                  Add
                </button>
              </div>
              <button className="btn btn-accent btn-sm" type="button" disabled={busy} onClick={() => void persistCategories()}>
                Save categories
              </button>
            </section>
          ) : null}
          {selectedCatalog ? (
            <section className="panel" style={{ flex: "1 1 360px", minWidth: 300 }} data-catalog-studio-item="true">
              <h2 className="h5">Item</h2>
              <label className="form-label" htmlFor="catalog-item-pick">Catalog item</label>
              <select
                id="catalog-item-pick"
                className="form-select mb-3"
                value={selectedItemId}
                onChange={(event) => {
                  const next = selectedCatalog.items.find((item) => item.id === event.target.value) ?? null;
                  setSelectedItemId(event.target.value);
                  loadItemForm(next);
                }}
              >
                {selectedCatalog.items.map((item) => (
                  <option key={item.id} value={item.id}>{item.name}</option>
                ))}
              </select>
              {selectedItem ? (
                <>
                  <div className="mb-2">
                    <label className="form-label" htmlFor="item-name">Name</label>
                    <input id="item-name" className="form-control" value={metaName} onChange={(event) => setMetaName(event.target.value)} />
                  </div>
                  <div className="mb-2">
                    <label className="form-label" htmlFor="item-detail">Detail</label>
                    <textarea id="item-detail" className="form-control" rows={2} value={metaDetail} onChange={(event) => setMetaDetail(event.target.value)} />
                  </div>
                  <div className="mb-2">
                    <label className="form-label" htmlFor="item-topic">Topic</label>
                    <input id="item-topic" className="form-control" value={metaTopic} onChange={(event) => setMetaTopic(event.target.value)} placeholder="e.g. Hardware" />
                  </div>
                  <div className="mb-3">
                    <label className="form-label" htmlFor="item-category">Category</label>
                    <select
                      id="item-category"
                      className="form-select"
                      value={metaCategoryId}
                      onChange={(event) => setMetaCategoryId(event.target.value)}
                    >
                      <option value="">— None —</option>
                      {selectedCatalog.categories.map((category) => (
                        <option key={category.id} value={category.id}>{category.name}</option>
                      ))}
                    </select>
                  </div>
                  <button className="btn btn-accent btn-sm mb-4" type="button" disabled={busy} onClick={() => void persistMeta()}>
                    Save item details
                  </button>
                  <h3 className="h6">Availability</h3>
                  <p className="text-secondary">Empty means everyone with the catalog module can see it. Otherwise at least one role or group must match.</p>
                  {availability.length === 0 ? (
                    <p className="text-secondary" data-availability-open="true">Open to everyone</p>
                  ) : (
                    <ul data-availability-rules="true">
                      {availability.map((rule, index) => (
                        <li key={`${rule.subjectKind}-${rule.role}-${rule.groupId}-${index}`}>
                          {rule.subjectKind === "ROLE" ? `Role ${rule.role}` : `Group ${rule.groupName ?? rule.groupId}`}
                          {" "}
                          <button
                            className="btn btn-link btn-sm p-0"
                            type="button"
                            onClick={() => setAvailability((current) => current.filter((_, i) => i !== index))}
                          >
                            Remove
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                  <div className="d-flex flex-wrap gap-2 align-items-end mb-2">
                    <div>
                      <label className="form-label" htmlFor="rule-kind">Add</label>
                      <select id="rule-kind" className="form-select form-select-sm" value={ruleKind} onChange={(event) => setRuleKind(event.target.value as "ROLE" | "GROUP")}>
                        <option value="ROLE">Role</option>
                        <option value="GROUP">Group</option>
                      </select>
                    </div>
                    {ruleKind === "ROLE" ? (
                      <div>
                        <label className="form-label" htmlFor="rule-role">Role</label>
                        <select id="rule-role" className="form-select form-select-sm" value={ruleRole} onChange={(event) => setRuleRole(event.target.value)}>
                          {roles.map((role) => (
                            <option key={role.code} value={role.code}>{role.code}</option>
                          ))}
                        </select>
                      </div>
                    ) : (
                      <div>
                        <label className="form-label" htmlFor="rule-group">Group</label>
                        <select id="rule-group" className="form-select form-select-sm" value={ruleGroupId} onChange={(event) => setRuleGroupId(event.target.value)}>
                          {groups.map((group) => (
                            <option key={group.id} value={group.id}>{group.name}</option>
                          ))}
                        </select>
                      </div>
                    )}
                    <button
                      className="btn btn-outline-secondary btn-sm"
                      type="button"
                      onClick={() => {
                        if (ruleKind === "ROLE") {
                          if (!ruleRole) {
                            return;
                          }
                          setAvailability((current) => [...current, { subjectKind: "ROLE", role: ruleRole }]);
                          return;
                        }
                        if (!ruleGroupId) {
                          return;
                        }
                        const group = groups.find((entry) => entry.id === ruleGroupId);
                        setAvailability((current) => [...current, {
                          subjectKind: "GROUP",
                          groupId: ruleGroupId,
                          groupName: group?.name ?? null,
                        }]);
                      }}
                    >
                      Add rule
                    </button>
                  </div>
                  <button className="btn btn-accent btn-sm" type="button" disabled={busy} onClick={() => void persistAvailability()}>
                    Save availability
                  </button>
                  <button className="btn btn-link btn-sm" type="button" disabled={busy} onClick={() => void reload()}>
                    Refresh
                  </button>
                </>
              ) : (
                <p className="text-secondary mb-0">This catalog has no items yet.</p>
              )}
            </section>
          ) : null}
        </div>
      )}
    </AppShell>
  );
}

type CatalogAdminResponseLike = {
  catalogs: CatalogAdminCatalog[];
};
