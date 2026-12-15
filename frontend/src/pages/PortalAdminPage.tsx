import { useEffect, useMemo, useState } from "react";
import type { DragEvent, FormEvent } from "react";
import { Link, Navigate } from "react-router-dom";
import { fetchGroups, fetchRecords, fetchTables, saveRecord } from "../api";
import type { DataRecord, Group, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const SECTION_KINDS = [
  "Topics",
  "Catalog",
  "Knowledge",
  "My HR",
  "Announcement",
  "Requests",
  "Approvals",
  "Notifications",
] as const;

const ASIDE_KINDS = new Set(["Requests", "Approvals", "Notifications"]);

const AUDIENCE_ROLES = ["", "EMPLOYEE", "HR_AGENT", "ADMIN"] as const;

type PageDraft = {
  title: string;
  slug: string;
  navLabel: string;
  published: string;
  sortOrder: string;
  audienceRole: string;
  audienceGroup: string;
};

type SectionDraft = {
  page: string;
  kind: string;
  title: string;
  body: string;
  published: string;
  sortOrder: string;
  audienceRole: string;
  audienceGroup: string;
};

const emptyPage: PageDraft = {
  title: "",
  slug: "",
  navLabel: "",
  published: "Yes",
  sortOrder: "100",
  audienceRole: "",
  audienceGroup: "",
};

const emptySection: SectionDraft = {
  page: "",
  kind: "Announcement",
  title: "",
  body: "",
  published: "Yes",
  sortOrder: "100",
  audienceRole: "",
  audienceGroup: "",
};

function audienceLabel(role: string | undefined, group: string | undefined): string {
  const parts: string[] = [];
  if (role) {
    parts.push(`role ${role}`);
  }
  if (group) {
    parts.push(`group ${group}`);
  }
  return parts.length === 0 ? "Everyone" : parts.join(" · ");
}

function reorderList<T>(items: T[], from: number, to: number): T[] {
  if (from === to || from < 0 || to < 0 || from >= items.length || to >= items.length) {
    return items;
  }
  const next = [...items];
  const [row] = next.splice(from, 1);
  next.splice(to, 0, row);
  return next;
}

function withSortOrders(rows: DataRecord[]): DataRecord[] {
  return rows.map((row, index) => ({
    ...row,
    values: {
      ...row.values,
      sort_order: String((index + 1) * 10),
    },
  }));
}

function previewBlurb(kind: string, title: string, body: string): string {
  if (body.trim()) {
    return body.trim();
  }
  switch (kind) {
    case "Topics":
      return "Topic tiles for browsing services";
    case "Catalog":
      return "Catalog items and search";
    case "Knowledge":
      return "Published help articles";
    case "My HR":
      return "Profile, cases, and letters summary";
    case "Requests":
      return "My open requests";
    case "Approvals":
      return "Pending approvals";
    case "Notifications":
      return "Recent notifications";
    default:
      return title || "Announcement";
  }
}

export function PortalAdminPage() {
  const { user } = useAuth();
  const [pageTable, setPageTable] = useState<TableSummary | null>(null);
  const [sectionTable, setSectionTable] = useState<TableSummary | null>(null);
  const [pages, setPages] = useState<DataRecord[]>([]);
  const [sections, setSections] = useState<DataRecord[]>([]);
  const [selectedPageId, setSelectedPageId] = useState<string>("");
  const [pageDraft, setPageDraft] = useState<PageDraft>(emptyPage);
  const [sectionDraft, setSectionDraft] = useState<SectionDraft>(emptySection);
  const [editingPageId, setEditingPageId] = useState<string | null>(null);
  const [editingSectionId, setEditingSectionId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);
  const [groups, setGroups] = useState<Group[]>([]);
  const [dragPageId, setDragPageId] = useState<string | null>(null);
  const [dragSectionId, setDragSectionId] = useState<string | null>(null);
  const [dropPageId, setDropPageId] = useState<string | null>(null);
  const [dropSectionId, setDropSectionId] = useState<string | null>(null);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    setLoading(true);
    Promise.all([fetchTables(), fetchGroups()])
      .then(async ([tables, listedGroups]) => {
        setGroups(listedGroups);
        const pagesTable = tables.find((table) => table.label === "Portal page" && table.applicationName === "Employee Center") ?? null;
        const sectionsTable = tables.find((table) => table.label === "Portal section" && table.applicationName === "Employee Center") ?? null;
        setPageTable(pagesTable);
        setSectionTable(sectionsTable);
        if (!pagesTable || !sectionsTable) {
          setPages([]);
          setSections([]);
          return;
        }
        const [pageRows, sectionRows] = await Promise.all([
          fetchRecords(pagesTable.id),
          fetchRecords(sectionsTable.id),
        ]);
        setPages(pageRows.sort((left, right) => Number(left.values.sort_order ?? 100) - Number(right.values.sort_order ?? 100)));
        setSections(sectionRows.sort((left, right) => Number(left.values.sort_order ?? 100) - Number(right.values.sort_order ?? 100)));
        setSelectedPageId((current) => current || pageRows[0]?.id || "");
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load portal configuration"))
      .finally(() => setLoading(false));
  }, [user, refresh]);

  const selectedPage = useMemo(
    () => pages.find((page) => page.id === selectedPageId) ?? null,
    [pages, selectedPageId],
  );

  const pageSections = useMemo(
    () => sections.filter((section) => section.values.page === selectedPageId),
    [sections, selectedPageId],
  );

  const previewMain = useMemo(
    () => pageSections.filter((section) => section.values.published !== "No" && !ASIDE_KINDS.has(section.values.kind ?? "")),
    [pageSections],
  );

  const previewAside = useMemo(
    () => pageSections.filter((section) => section.values.published !== "No" && ASIDE_KINDS.has(section.values.kind ?? "")),
    [pageSections],
  );

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  function selectPage(pageId: string) {
    setSelectedPageId(pageId);
    setSectionDraft((current) => ({ ...current, page: pageId }));
  }

  function startEditPage(row: DataRecord) {
    setEditingPageId(row.id);
    setPageDraft({
      title: row.values.title ?? "",
      slug: row.values.slug ?? "",
      navLabel: row.values.nav_label ?? "",
      published: row.values.published || "Yes",
      sortOrder: row.values.sort_order || "100",
      audienceRole: row.values.audience_role ?? "",
      audienceGroup: row.values.audience_group ?? "",
    });
  }

  function startEditSection(row: DataRecord) {
    setEditingSectionId(row.id);
    setSectionDraft({
      page: row.values.page ?? selectedPageId,
      kind: row.values.kind ?? "Announcement",
      title: row.values.title ?? "",
      body: row.values.body ?? "",
      published: row.values.published || "Yes",
      sortOrder: row.values.sort_order || "100",
      audienceRole: row.values.audience_role ?? "",
      audienceGroup: row.values.audience_group ?? "",
    });
  }

  async function persistPageOrder(nextPages: DataRecord[]) {
    if (!pageTable) {
      return;
    }
    const ordered = withSortOrders(nextPages);
    setPages(ordered);
    setSaving(true);
    setError(null);
    try {
      await Promise.all(ordered.map((row) => saveRecord(pageTable.id, { ...row.values }, row.id)));
      setNotice("Page order saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save page order");
      setRefresh((value) => value + 1);
    } finally {
      setSaving(false);
    }
  }

  async function persistSectionOrder(nextForPage: DataRecord[]) {
    if (!sectionTable) {
      return;
    }
    const orderedPage = withSortOrders(nextForPage);
    const others = sections.filter((section) => section.values.page !== selectedPageId);
    const merged = [...others, ...orderedPage].sort(
      (left, right) => Number(left.values.sort_order ?? 100) - Number(right.values.sort_order ?? 100),
    );
    setSections(merged);
    setSaving(true);
    setError(null);
    try {
      await Promise.all(orderedPage.map((row) => saveRecord(sectionTable.id, { ...row.values }, row.id)));
      setNotice("Section order saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save section order");
      setRefresh((value) => value + 1);
    } finally {
      setSaving(false);
    }
  }

  async function movePage(pageId: string, delta: number) {
    const from = pages.findIndex((page) => page.id === pageId);
    if (from < 0) {
      return;
    }
    await persistPageOrder(reorderList(pages, from, from + delta));
  }

  async function moveSection(sectionId: string, delta: number) {
    const from = pageSections.findIndex((section) => section.id === sectionId);
    if (from < 0) {
      return;
    }
    await persistSectionOrder(reorderList(pageSections, from, from + delta));
  }

  function onPageDragStart(event: DragEvent, pageId: string) {
    setDragPageId(pageId);
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", pageId);
  }

  async function onPageDrop(targetId: string) {
    if (!dragPageId || dragPageId === targetId) {
      setDragPageId(null);
      setDropPageId(null);
      return;
    }
    const from = pages.findIndex((page) => page.id === dragPageId);
    const to = pages.findIndex((page) => page.id === targetId);
    setDragPageId(null);
    setDropPageId(null);
    await persistPageOrder(reorderList(pages, from, to));
  }

  function onSectionDragStart(event: DragEvent, sectionId: string) {
    setDragSectionId(sectionId);
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", sectionId);
  }

  async function onSectionDrop(targetId: string) {
    if (!dragSectionId || dragSectionId === targetId) {
      setDragSectionId(null);
      setDropSectionId(null);
      return;
    }
    const from = pageSections.findIndex((section) => section.id === dragSectionId);
    const to = pageSections.findIndex((section) => section.id === targetId);
    setDragSectionId(null);
    setDropSectionId(null);
    await persistSectionOrder(reorderList(pageSections, from, to));
  }

  async function savePage(event: FormEvent) {
    event.preventDefault();
    if (!pageTable) {
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await saveRecord(pageTable.id, {
        title: pageDraft.title.trim(),
        slug: pageDraft.slug.trim().toLowerCase(),
        nav_label: pageDraft.navLabel.trim() || pageDraft.title.trim(),
        published: pageDraft.published,
        sort_order: pageDraft.sortOrder.trim() || "100",
        audience_role: pageDraft.audienceRole.trim(),
        audience_group: pageDraft.audienceGroup.trim(),
      }, editingPageId ?? undefined);
      setEditingPageId(null);
      setPageDraft(emptyPage);
      setRefresh((value) => value + 1);
      setNotice(editingPageId ? "Page saved" : "Page added");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the page");
    } finally {
      setSaving(false);
    }
  }

  async function saveSection(event: FormEvent) {
    event.preventDefault();
    if (!sectionTable) {
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      await saveRecord(sectionTable.id, {
        page: sectionDraft.page || selectedPageId,
        kind: sectionDraft.kind,
        title: sectionDraft.title.trim(),
        body: sectionDraft.body.trim(),
        published: sectionDraft.published,
        sort_order: sectionDraft.sortOrder.trim() || "100",
        audience_role: sectionDraft.audienceRole.trim(),
        audience_group: sectionDraft.audienceGroup.trim(),
      }, editingSectionId ?? undefined);
      setEditingSectionId(null);
      setSectionDraft({ ...emptySection, page: selectedPageId });
      setRefresh((value) => value + 1);
      setNotice(editingSectionId ? "Section saved" : "Section added");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the section");
    } finally {
      setSaving(false);
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Designer</p>
          <h1 className="h2 mb-1">Portal designer</h1>
          <p className="text-secondary mb-0">
            Drag pages and sections to reorder. Live preview shows main and aside layout for the selected page.
          </p>
        </div>
        <div className="d-flex flex-wrap gap-2">
          <Link className="btn btn-outline-secondary btn-sm" to="/portal">Open portal</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/journeys">Journey designer</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin">Admin home</Link>
        </div>
      </div>

      {error ? <div className="alert alert-danger mx-3">{error}</div> : null}
      {notice ? <div className="alert alert-success mx-3">{notice}</div> : null}

      {loading ? <p className="page-status">Loading portal configuration…</p> : null}

      {!loading && (!pageTable || !sectionTable) ? (
        <section className="empty-panel">
          <h2 className="h5">Employee Center is not installed</h2>
          <p className="mb-0 text-secondary">Install or upgrade the Employee Center application, then return here.</p>
        </section>
      ) : null}

      {!loading && pageTable && sectionTable ? (
        <div className="designer-shell">
          <div className="designer-toolbar">
            <div className="designer-toolbar-meta">
              <strong>{selectedPage?.values.title || selectedPage?.values.slug || "Portal pages"}</strong>
              {selectedPage ? (
                <span className={`status-pill ${selectedPage.values.published === "No" ? "" : "hr-state-open"}`}>
                  {selectedPage.values.published === "No" ? "Hidden" : "Published"}
                </span>
              ) : null}
              <span className="status-pill">Visual</span>
              {selectedPage?.values.slug ? <span className="text-secondary">/{selectedPage.values.slug}</span> : null}
            </div>
            <div className="designer-toolbar-actions">
              <span className="text-secondary">{pages.length} pages · {pageSections.length} sections</span>
            </div>
          </div>

          <div className="designer-layout designer-layout-preview">
            <aside className="designer-panel" aria-label="Pages">
              <div className="designer-panel-head">
                <h2>Pages</h2>
                <span className="text-secondary">{pages.length}</span>
              </div>
              <ul className="designer-list designer-sidebar-list">
                {pages.map((page, index) => (
                  <li key={page.id}>
                    <div
                      className={[
                        "designer-list-item",
                        selectedPageId === page.id ? "is-active" : "",
                        dragPageId === page.id ? "is-dragging" : "",
                        dropPageId === page.id ? "is-drop-target" : "",
                      ].filter(Boolean).join(" ")}
                      draggable={!saving}
                      onDragStart={(event) => onPageDragStart(event, page.id)}
                      onDragOver={(event) => {
                        event.preventDefault();
                        setDropPageId(page.id);
                      }}
                      onDragLeave={() => setDropPageId((current) => (current === page.id ? null : current))}
                      onDrop={(event) => {
                        event.preventDefault();
                        void onPageDrop(page.id);
                      }}
                      onDragEnd={() => {
                        setDragPageId(null);
                        setDropPageId(null);
                      }}
                    >
                      <button
                        type="button"
                        className="designer-drag-handle"
                        aria-label={`Drag ${page.values.title || page.values.slug}`}
                        title="Drag to reorder"
                      >
                        ⋮⋮
                      </button>
                      <button
                        type="button"
                        className="designer-list-select"
                        onClick={() => selectPage(page.id)}
                        aria-current={selectedPageId === page.id ? "true" : undefined}
                      >
                        <span className="designer-list-title">{page.values.title || page.values.slug}</span>
                        <span className="designer-list-meta">
                          /{page.values.slug}
                          {" · "}
                          {audienceLabel(page.values.audience_role, page.values.audience_group)}
                        </span>
                      </button>
                      <div className="designer-list-actions">
                        <button className="btn btn-outline-secondary btn-sm" type="button" disabled={saving || index === 0} onClick={() => void movePage(page.id, -1)}>
                          Up
                        </button>
                        <button className="btn btn-outline-secondary btn-sm" type="button" disabled={saving || index === pages.length - 1} onClick={() => void movePage(page.id, 1)}>
                          Down
                        </button>
                        <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => startEditPage(page)}>
                          Edit
                        </button>
                      </div>
                    </div>
                  </li>
                ))}
              </ul>
              <div className="designer-panel-body">
                <form className="designer-form" onSubmit={savePage}>
                  <h3 className="h6 mb-0">{editingPageId ? "Edit page" : "Add page"}</h3>
                  <div className="designer-form-grid">
                    <div className="span-2">
                      <label className="form-label" htmlFor="portal-page-title">Title</label>
                      <input
                        id="portal-page-title"
                        className="form-control form-control-sm"
                        value={pageDraft.title}
                        onChange={(event) => setPageDraft({ ...pageDraft, title: event.target.value })}
                        required
                      />
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-slug">Slug</label>
                      <input
                        id="portal-page-slug"
                        className="form-control form-control-sm"
                        value={pageDraft.slug}
                        onChange={(event) => setPageDraft({ ...pageDraft, slug: event.target.value })}
                        required
                      />
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-nav">Nav label</label>
                      <input
                        id="portal-page-nav"
                        className="form-control form-control-sm"
                        value={pageDraft.navLabel}
                        onChange={(event) => setPageDraft({ ...pageDraft, navLabel: event.target.value })}
                      />
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-published">Published</label>
                      <select
                        id="portal-page-published"
                        className="form-select form-select-sm"
                        value={pageDraft.published}
                        onChange={(event) => setPageDraft({ ...pageDraft, published: event.target.value })}
                      >
                        <option value="Yes">Yes</option>
                        <option value="No">No</option>
                      </select>
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-sort">Sort</label>
                      <input
                        id="portal-page-sort"
                        className="form-control form-control-sm"
                        value={pageDraft.sortOrder}
                        onChange={(event) => setPageDraft({ ...pageDraft, sortOrder: event.target.value })}
                      />
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-audience-role">Audience role</label>
                      <select
                        id="portal-page-audience-role"
                        className="form-select form-select-sm"
                        value={pageDraft.audienceRole}
                        onChange={(event) => setPageDraft({ ...pageDraft, audienceRole: event.target.value })}
                      >
                        {AUDIENCE_ROLES.map((role) => (
                          <option key={role || "anyone"} value={role}>{role || "Anyone"}</option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <label className="form-label" htmlFor="portal-page-audience-group">Audience group</label>
                      <select
                        id="portal-page-audience-group"
                        className="form-select form-select-sm"
                        value={pageDraft.audienceGroup}
                        onChange={(event) => setPageDraft({ ...pageDraft, audienceGroup: event.target.value })}
                      >
                        <option value="">Anyone</option>
                        {groups.map((group) => (
                          <option key={group.id} value={group.name}>{group.name}</option>
                        ))}
                      </select>
                    </div>
                  </div>
                  <div className="designer-form-actions">
                    <button className="btn btn-accent btn-sm" type="submit" disabled={saving}>
                      {editingPageId ? "Save page" : "Add page"}
                    </button>
                    {editingPageId ? (
                      <button
                        className="btn btn-outline-secondary btn-sm"
                        type="button"
                        onClick={() => {
                          setEditingPageId(null);
                          setPageDraft(emptyPage);
                        }}
                      >
                        Cancel
                      </button>
                    ) : null}
                  </div>
                </form>
              </div>
            </aside>

            <section className="designer-panel" aria-live="polite">
              <div className="designer-panel-head">
                <h2>
                  Sections
                  {selectedPage ? ` · ${selectedPage.values.title || selectedPage.values.slug}` : ""}
                </h2>
                <span className="text-secondary">{pageSections.length}</span>
              </div>

              {!selectedPageId ? (
                <div className="designer-empty">
                  <h2>Select a page</h2>
                  <p className="mb-0">Choose a portal page to manage its sections.</p>
                </div>
              ) : (
                <>
                  <div className="designer-panel-body">
                    {pageSections.length === 0 ? (
                      <p className="text-secondary mb-0">No sections yet. Add one below.</p>
                    ) : (
                      pageSections.map((section, index) => {
                        const kind = section.values.kind ?? "";
                        const aside = ASIDE_KINDS.has(kind);
                        return (
                          <article
                            key={section.id}
                            className={[
                              "designer-section-card",
                              dragSectionId === section.id ? "is-dragging" : "",
                              dropSectionId === section.id ? "is-drop-target" : "",
                            ].filter(Boolean).join(" ")}
                            draggable={!saving}
                            onDragStart={(event) => onSectionDragStart(event, section.id)}
                            onDragOver={(event) => {
                              event.preventDefault();
                              setDropSectionId(section.id);
                            }}
                            onDragLeave={() => setDropSectionId((current) => (current === section.id ? null : current))}
                            onDrop={(event) => {
                              event.preventDefault();
                              void onSectionDrop(section.id);
                            }}
                            onDragEnd={() => {
                              setDragSectionId(null);
                              setDropSectionId(null);
                            }}
                          >
                            <div className="designer-section-top">
                              <button type="button" className="designer-drag-handle" aria-label={`Drag ${kind}`} title="Drag to reorder">
                                ⋮⋮
                              </button>
                              <div className="designer-section-title">
                                <span className="designer-kind">{kind || "Section"}</span>
                                {section.values.title ? <strong>{section.values.title}</strong> : null}
                              </div>
                              <div className="designer-list-actions">
                                <span className={`status-pill ${section.values.published === "No" ? "" : "hr-state-open"}`}>
                                  {section.values.published === "No" ? "Hidden" : "Published"}
                                </span>
                                <span className="status-pill">{aside ? "Aside" : "Main"}</span>
                                <button className="btn btn-outline-secondary btn-sm" type="button" disabled={saving || index === 0} onClick={() => void moveSection(section.id, -1)}>
                                  Up
                                </button>
                                <button className="btn btn-outline-secondary btn-sm" type="button" disabled={saving || index === pageSections.length - 1} onClick={() => void moveSection(section.id, 1)}>
                                  Down
                                </button>
                                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => startEditSection(section)}>
                                  Edit
                                </button>
                              </div>
                            </div>
                            <p className="designer-list-meta mb-0">
                              Sort {section.values.sort_order || "100"}
                              {" · "}
                              {audienceLabel(section.values.audience_role, section.values.audience_group)}
                              {section.values.body ? ` · ${section.values.body.slice(0, 120)}${section.values.body.length > 120 ? "…" : ""}` : ""}
                            </p>
                          </article>
                        );
                      })
                    )}
                  </div>

                  <div className="designer-panel-body">
                    <form className="designer-form" onSubmit={saveSection}>
                      <h3 className="h6 mb-0">{editingSectionId ? "Edit section" : "Add section"}</h3>
                      <div className="designer-form-grid">
                        <div>
                          <label className="form-label" htmlFor="portal-section-kind">Kind</label>
                          <select
                            id="portal-section-kind"
                            className="form-select form-select-sm"
                            value={sectionDraft.kind}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, kind: event.target.value })}
                          >
                            {SECTION_KINDS.map((kind) => (
                              <option key={kind} value={kind}>{kind}</option>
                            ))}
                          </select>
                        </div>
                        <div>
                          <label className="form-label" htmlFor="portal-section-title">Title</label>
                          <input
                            id="portal-section-title"
                            className="form-control form-control-sm"
                            value={sectionDraft.title}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, title: event.target.value })}
                          />
                        </div>
                        <div>
                          <label className="form-label" htmlFor="portal-section-published">Published</label>
                          <select
                            id="portal-section-published"
                            className="form-select form-select-sm"
                            value={sectionDraft.published}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, published: event.target.value })}
                          >
                            <option value="Yes">Yes</option>
                            <option value="No">No</option>
                          </select>
                        </div>
                        <div>
                          <label className="form-label" htmlFor="portal-section-sort">Sort</label>
                          <input
                            id="portal-section-sort"
                            className="form-control form-control-sm"
                            value={sectionDraft.sortOrder}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, sortOrder: event.target.value })}
                          />
                        </div>
                        <div>
                          <label className="form-label" htmlFor="portal-section-audience-role">Audience role</label>
                          <select
                            id="portal-section-audience-role"
                            className="form-select form-select-sm"
                            value={sectionDraft.audienceRole}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, audienceRole: event.target.value })}
                          >
                            {AUDIENCE_ROLES.map((role) => (
                              <option key={role || "anyone"} value={role}>{role || "Anyone"}</option>
                            ))}
                          </select>
                        </div>
                        <div>
                          <label className="form-label" htmlFor="portal-section-audience-group">Audience group</label>
                          <select
                            id="portal-section-audience-group"
                            className="form-select form-select-sm"
                            value={sectionDraft.audienceGroup}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, audienceGroup: event.target.value })}
                          >
                            <option value="">Anyone</option>
                            {groups.map((group) => (
                              <option key={group.id} value={group.name}>{group.name}</option>
                            ))}
                          </select>
                        </div>
                        <div className="span-2">
                          <label className="form-label" htmlFor="portal-section-body">Body</label>
                          <textarea
                            id="portal-section-body"
                            className="form-control form-control-sm"
                            rows={3}
                            value={sectionDraft.body}
                            onChange={(event) => setSectionDraft({ ...sectionDraft, body: event.target.value })}
                          />
                        </div>
                      </div>
                      <div className="designer-form-actions">
                        <button className="btn btn-accent btn-sm" type="submit" disabled={saving || !selectedPageId}>
                          {editingSectionId ? "Save section" : "Add section"}
                        </button>
                        {editingSectionId ? (
                          <button
                            className="btn btn-outline-secondary btn-sm"
                            type="button"
                            onClick={() => {
                              setEditingSectionId(null);
                              setSectionDraft({ ...emptySection, page: selectedPageId });
                            }}
                          >
                            Cancel
                          </button>
                        ) : null}
                      </div>
                    </form>
                  </div>
                </>
              )}
            </section>

            <section className="designer-panel portal-preview-panel" aria-label="Live preview">
              <div className="designer-panel-head">
                <h2>Live preview</h2>
                <span className="text-secondary">Employee view</span>
              </div>
              <div className="designer-panel-body">
                {!selectedPage ? (
                  <p className="text-secondary mb-0">Select a page to preview.</p>
                ) : (
                  <div className="portal-preview" data-testid="portal-live-preview">
                    <div className="portal-preview-nav" aria-label="Preview navigation">
                      {pages.filter((page) => page.values.published !== "No").map((page) => (
                        <button
                          key={page.id}
                          type="button"
                          className={`portal-preview-nav-item ${page.id === selectedPageId ? "is-active" : ""}`}
                          onClick={() => selectPage(page.id)}
                        >
                          {page.values.nav_label || page.values.title || page.values.slug}
                        </button>
                      ))}
                    </div>
                    <div className="portal-preview-shell">
                      <div className="portal-preview-main">
                        <p className="portal-preview-kicker">/{selectedPage.values.slug}</p>
                        <h3 className="h5">{selectedPage.values.title || selectedPage.values.slug}</h3>
                        {previewMain.length === 0 ? (
                          <p className="text-secondary mb-0">No main sections published.</p>
                        ) : (
                          previewMain.map((section) => (
                            <article key={section.id} className="portal-preview-block">
                              <span className="designer-kind">{section.values.kind}</span>
                              <strong>{section.values.title || section.values.kind}</strong>
                              <p className="mb-0 text-secondary">
                                {previewBlurb(section.values.kind ?? "", section.values.title ?? "", section.values.body ?? "")}
                              </p>
                            </article>
                          ))
                        )}
                      </div>
                      <aside className="portal-preview-aside">
                        <p className="portal-preview-kicker">Aside</p>
                        {previewAside.length === 0 ? (
                          <p className="text-secondary mb-0">No aside widgets.</p>
                        ) : (
                          previewAside.map((section) => (
                            <article key={section.id} className="portal-preview-block">
                              <span className="designer-kind">{section.values.kind}</span>
                              <strong>{section.values.title || section.values.kind}</strong>
                              <p className="mb-0 text-secondary">
                                {previewBlurb(section.values.kind ?? "", section.values.title ?? "", section.values.body ?? "")}
                              </p>
                            </article>
                          ))
                        )}
                      </aside>
                    </div>
                  </div>
                )}
              </div>
            </section>
          </div>
        </div>
      ) : null}
    </AppShell>
  );
}
