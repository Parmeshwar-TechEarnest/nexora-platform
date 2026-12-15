import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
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
  const [saving, setSaving] = useState(false);
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);
  const [groups, setGroups] = useState<Group[]>([]);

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

  async function savePage(event: FormEvent) {
    event.preventDefault();
    if (!pageTable) {
      return;
    }
    setSaving(true);
    setError(null);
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
            Configure Employee Center pages and sections. Audience role or group limits who sees each page or section.
          </p>
        </div>
        <div className="d-flex flex-wrap gap-2">
          <Link className="btn btn-outline-secondary btn-sm" to="/portal">Open portal</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/journeys">Journey designer</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin">Admin home</Link>
        </div>
      </div>

      {error ? <div className="alert alert-danger mx-3">{error}</div> : null}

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
              {selectedPage?.values.slug ? <span className="text-secondary">/{selectedPage.values.slug}</span> : null}
            </div>
            <div className="designer-toolbar-actions">
              <span className="text-secondary">{pages.length} pages · {pageSections.length} sections</span>
            </div>
          </div>

          <div className="designer-layout">
            <aside className="designer-panel" aria-label="Pages">
              <div className="designer-panel-head">
                <h2>Pages</h2>
                <span className="text-secondary">{pages.length}</span>
              </div>
              <div className="designer-panel-body designer-pick">
                <label className="form-label" htmlFor="portal-page-pick">Select page</label>
                <select
                  id="portal-page-pick"
                  className="form-select form-select-sm"
                  value={selectedPageId}
                  onChange={(event) => selectPage(event.target.value)}
                >
                  {pages.length === 0 ? <option value="">No pages</option> : null}
                  {pages.map((page) => (
                    <option key={page.id} value={page.id}>
                      {page.values.title || page.values.slug}
                    </option>
                  ))}
                </select>
              </div>
              <ul className="designer-list designer-sidebar-list">
                {pages.map((page) => (
                  <li key={page.id}>
                    <div className={`designer-list-item ${selectedPageId === page.id ? "is-active" : ""}`}>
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
                          {page.values.published === "No" ? "Hidden" : "Published"}
                          {" · "}
                          {audienceLabel(page.values.audience_role, page.values.audience_group)}
                          {" · sort "}
                          {page.values.sort_order || "100"}
                        </span>
                      </button>
                      <div className="designer-list-actions">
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
                      pageSections.map((section) => {
                        const kind = section.values.kind ?? "";
                        const aside = ASIDE_KINDS.has(kind);
                        return (
                          <article key={section.id} className="designer-section-card">
                            <div className="designer-section-top">
                              <div className="designer-section-title">
                                <span className="designer-kind">{kind || "Section"}</span>
                                {section.values.title ? <strong>{section.values.title}</strong> : null}
                              </div>
                              <div className="designer-list-actions">
                                <span className={`status-pill ${section.values.published === "No" ? "" : "hr-state-open"}`}>
                                  {section.values.published === "No" ? "Hidden" : "Published"}
                                </span>
                                <span className="status-pill">{aside ? "Aside" : "Main"}</span>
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
          </div>
        </div>
      ) : null}
    </AppShell>
  );
}
