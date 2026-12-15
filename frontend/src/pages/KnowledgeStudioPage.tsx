import { useEffect, useMemo, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import {
  fetchDirectoryRoles,
  fetchGroups,
  fetchKnowledgeArticle,
  fetchKnowledgeTree,
  fetchTopKnowledge,
  saveKnowledgeArticle,
  saveKnowledgeArticleAudience,
  saveKnowledgeBase,
  saveKnowledgeBaseAudience,
  saveKnowledgeCategories,
  transitionKnowledgeArticle,
} from "../api";
import type {
  DirectoryRole,
  Group,
  KnowledgeArticle,
  KnowledgeArticleState,
  KnowledgeArticleSummary,
  KnowledgeAudienceRule,
  KnowledgeBase,
  KnowledgeCategory,
  KnowledgeTopArticle,
} from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const TRANSITIONS: Record<string, KnowledgeArticleState[]> = {
  DRAFT: ["REVIEW"],
  REVIEW: ["DRAFT", "PUBLISHED"],
  PUBLISHED: ["DRAFT", "RETIRED"],
  RETIRED: ["DRAFT"],
};

export function KnowledgeStudioPage() {
  const { user } = useAuth();
  const [bases, setBases] = useState<KnowledgeBase[]>([]);
  const [selectedBaseId, setSelectedBaseId] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [categoryDrafts, setCategoryDrafts] = useState<Array<KnowledgeCategory & { key: string }>>([]);
  const [newCategoryName, setNewCategoryName] = useState("");
  const [newBaseName, setNewBaseName] = useState("");
  const [articleTitle, setArticleTitle] = useState("");
  const [articleBody, setArticleBody] = useState("");
  const [articleCategoryId, setArticleCategoryId] = useState("");
  const [editingArticleId, setEditingArticleId] = useState<string | null>(null);
  const [articleDetail, setArticleDetail] = useState<KnowledgeArticle | null>(null);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [baseAudience, setBaseAudience] = useState<KnowledgeAudienceRule[]>([]);
  const [articleAudience, setArticleAudience] = useState<KnowledgeAudienceRule[]>([]);
  const [baseRuleKind, setBaseRuleKind] = useState<"ROLE" | "GROUP">("ROLE");
  const [baseRuleRole, setBaseRuleRole] = useState("EMPLOYEE");
  const [baseRuleGroupId, setBaseRuleGroupId] = useState("");
  const [articleRuleKind, setArticleRuleKind] = useState<"ROLE" | "GROUP">("ROLE");
  const [articleRuleRole, setArticleRuleRole] = useState("EMPLOYEE");
  const [articleRuleGroupId, setArticleRuleGroupId] = useState("");
  const [topArticles, setTopArticles] = useState<KnowledgeTopArticle[]>([]);
  const [topSort, setTopSort] = useState<"views" | "helpful">("views");

  const selectedBase = useMemo(
    () => bases.find((base) => base.id === selectedBaseId) ?? null,
    [bases, selectedBaseId],
  );

  function applyTree(rows: KnowledgeBase[]) {
    setBases(rows);
    const baseId = selectedBaseId && rows.some((row) => row.id === selectedBaseId)
      ? selectedBaseId
      : rows[0]?.id ?? "";
    setSelectedBaseId(baseId);
    const base = rows.find((row) => row.id === baseId) ?? null;
    setCategoryDrafts((base?.categories ?? []).map((category) => ({ ...category, key: category.id })));
    setBaseAudience(base?.audience ?? []);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchKnowledgeTree(), fetchDirectoryRoles(), fetchGroups(), fetchTopKnowledge("views", 10)])
      .then(([tree, loadedRoles, loadedGroups, top]) => {
        applyTree(tree.bases);
        setRoles(loadedRoles);
        setGroups(loadedGroups);
        setTopArticles(top);
        if (loadedRoles[0]?.code) {
          setBaseRuleRole(loadedRoles[0].code);
          setArticleRuleRole(loadedRoles[0].code);
        }
        if (loadedGroups[0]?.id) {
          setBaseRuleGroupId(loadedGroups[0].id);
          setArticleRuleGroupId(loadedGroups[0].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load knowledge"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  useEffect(() => {
    if (!selectedBase) {
      setCategoryDrafts([]);
      setBaseAudience([]);
      return;
    }
    setCategoryDrafts(selectedBase.categories.map((category) => ({ ...category, key: category.id })));
    setBaseAudience(selectedBase.audience ?? []);
    setEditingArticleId(null);
    setArticleDetail(null);
    setArticleAudience([]);
    setArticleTitle("");
    setArticleBody("");
    setArticleCategoryId(selectedBase.categories[0]?.id ?? "");
  }, [selectedBaseId]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function createBase() {
    const name = newBaseName.trim();
    if (!name) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveKnowledgeBase({ name, detail: "", active: true });
      const tree = await fetchKnowledgeTree();
      applyTree(tree.bases);
      setSelectedBaseId(saved.id);
      setNewBaseName("");
      setMessage(`Created ${saved.name}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create knowledge base");
    } finally {
      setBusy(false);
    }
  }

  async function persistCategories() {
    if (!selectedBase) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveKnowledgeCategories(
        selectedBase.id,
        categoryDrafts.map((category, index) => ({
          id: category.id.startsWith("new-") ? undefined : category.id,
          name: category.name,
          detail: category.detail,
          position: index + 1,
        })),
      );
      setBases((current) => current.map((base) => (base.id === saved.id ? saved : base)));
      setCategoryDrafts(saved.categories.map((category) => ({ ...category, key: category.id })));
      setBaseAudience(saved.audience ?? []);
      setMessage("Categories saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save categories");
    } finally {
      setBusy(false);
    }
  }

  async function persistBaseAudience() {
    if (!selectedBase) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveKnowledgeBaseAudience(
        selectedBase.id,
        baseAudience.map((rule) => ({
          subjectKind: rule.subjectKind,
          role: rule.role ?? undefined,
          groupId: rule.groupId ?? undefined,
        })),
      );
      setBases((current) => current.map((base) => (base.id === saved.id ? saved : base)));
      setBaseAudience(saved.audience ?? []);
      setMessage(baseAudience.length === 0 ? "Knowledge base open to everyone" : "Knowledge base audience saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save audience");
    } finally {
      setBusy(false);
    }
  }

  function editArticle(article: KnowledgeArticleSummary) {
    setEditingArticleId(article.id);
    setArticleTitle(article.title);
    setArticleCategoryId(article.categoryId ?? "");
    setArticleBody("");
    setArticleDetail(null);
    setArticleAudience([]);
    void fetchKnowledgeArticle(article.id)
      .then((full) => {
        setArticleBody(full.body);
        setArticleDetail(full);
        setArticleAudience(full.audience ?? []);
      })
      .catch(() => undefined);
  }

  async function persistArticle() {
    if (!selectedBase || !articleTitle.trim()) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveKnowledgeArticle({
        id: editingArticleId ?? undefined,
        knowledgeBaseId: selectedBase.id,
        categoryId: articleCategoryId || null,
        title: articleTitle.trim(),
        body: articleBody,
      });
      const tree = await fetchKnowledgeTree();
      applyTree(tree.bases);
      setSelectedBaseId(saved.knowledgeBaseId);
      setEditingArticleId(saved.id);
      setArticleDetail(saved);
      setArticleAudience(saved.audience ?? []);
      setMessage(
        saved.state === "DRAFT" && editingArticleId
          ? `Saved ${saved.number} (now draft)`
          : `Saved ${saved.number}`,
      );
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save article");
    } finally {
      setBusy(false);
    }
  }

  async function moveArticle(next: KnowledgeArticleState) {
    if (!editingArticleId) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await transitionKnowledgeArticle(editingArticleId, next);
      const tree = await fetchKnowledgeTree();
      applyTree(tree.bases);
      setSelectedBaseId(saved.knowledgeBaseId);
      setArticleDetail(saved);
      setArticleAudience(saved.audience ?? []);
      setMessage(`${saved.number} → ${saved.state}${saved.state === "PUBLISHED" ? ` (v${saved.version})` : ""}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to change article state");
    } finally {
      setBusy(false);
    }
  }

  async function persistArticleAudience() {
    if (!editingArticleId) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved = await saveKnowledgeArticleAudience(
        editingArticleId,
        articleAudience.map((rule) => ({
          subjectKind: rule.subjectKind,
          role: rule.role ?? undefined,
          groupId: rule.groupId ?? undefined,
        })),
      );
      setArticleDetail(saved);
      setArticleAudience(saved.audience ?? []);
      setMessage(articleAudience.length === 0 ? "Article open to everyone who can see the KB" : "Article audience saved");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save article audience");
    } finally {
      setBusy(false);
    }
  }

  const currentState = articleDetail?.state ?? "DRAFT";
  const nextStates = editingArticleId ? (TRANSITIONS[currentState] ?? []) : [];

  return (
    <AppShell workspace="studio">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Developer Studio</p>
          <h1 className="h2 mb-1">Knowledge</h1>
          <p className="text-secondary mb-0">
            Publish workflow plus audience by role or group. Portal shows published articles the user may see.
          </p>
        </div>
        <Link className="btn btn-outline-secondary btn-sm" to="/studio">Studio home</Link>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {message ? <div className="alert alert-success" role="status">{message}</div> : null}
      <section className="panel mb-3" data-knowledge-top-report="true">
        <div className="d-flex flex-wrap gap-2 align-items-center justify-content-between mb-2">
          <h2 className="h5 mb-0">Top articles</h2>
          <div className="d-flex gap-2">
            <select
              className="form-select form-select-sm"
              aria-label="Sort top articles"
              value={topSort}
              onChange={(event) => {
                const next = event.target.value === "helpful" ? "helpful" : "views";
                setTopSort(next);
                void fetchTopKnowledge(next, 10)
                  .then(setTopArticles)
                  .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load top articles"));
              }}
            >
              <option value="views">By views</option>
              <option value="helpful">By helpful</option>
            </select>
          </div>
        </div>
        {topArticles.length === 0 ? (
          <p className="text-secondary mb-0">No article stats yet.</p>
        ) : (
          <ol className="mb-0">
            {topArticles.map((row) => (
              <li key={row.id}>
                <strong>{row.number}</strong> · {row.title}
                <span className="text-secondary">
                  {" "}· {row.viewCount} views · {row.helpfulCount} helpful · {row.notHelpfulCount} not helpful
                  {row.knowledgeBaseName ? ` · ${row.knowledgeBaseName}` : ""}
                </span>
              </li>
            ))}
          </ol>
        )}
      </section>
      <div className="d-flex flex-wrap gap-3">
        <section className="panel" style={{ minWidth: 220, flex: "0 0 240px" }} data-knowledge-bases="true">
          <h2 className="h5">Knowledge bases</h2>
          <ul className="mb-3 list-unstyled">
            {bases.map((base) => (
              <li key={base.id}>
                <button
                  className={`btn btn-link p-0 ${base.id === selectedBaseId ? "fw-semibold" : ""}`}
                  type="button"
                  onClick={() => setSelectedBaseId(base.id)}
                >
                  {base.name}
                </button>
                <div className="text-secondary small">{base.articleCount} articles · {base.categories.length} categories</div>
              </li>
            ))}
          </ul>
          <div className="d-flex gap-2">
            <input
              className="form-control form-control-sm"
              placeholder="New KB name"
              value={newBaseName}
              onChange={(event) => setNewBaseName(event.target.value)}
            />
            <button className="btn btn-outline-secondary btn-sm" type="button" disabled={busy} onClick={() => void createBase()}>
              Add
            </button>
          </div>
        </section>
        {selectedBase ? (
          <section className="panel" style={{ flex: "1 1 300px", minWidth: 260 }} data-knowledge-categories="true">
            <h2 className="h5">Categories · {selectedBase.name}</h2>
            {categoryDrafts.map((category) => (
              <div className="mb-2 d-flex gap-2" key={category.key}>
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
                    { key: `new-${Date.now()}`, id: `new-${Date.now()}`, name, detail: "", position: current.length + 1 },
                  ]);
                  setNewCategoryName("");
                }}
              >
                Add
              </button>
            </div>
            <button className="btn btn-accent btn-sm mb-4" type="button" disabled={busy} onClick={() => void persistCategories()}>
              Save categories
            </button>
            <div data-knowledge-base-audience="true">
              <h3 className="h6">KB audience</h3>
              <p className="text-secondary small">Empty means everyone. Otherwise at least one role or group must match.</p>
              {baseAudience.length === 0 ? (
                <p className="text-secondary" data-kb-audience-open="true">Open to everyone</p>
              ) : (
                <ul data-kb-audience-rules="true">
                  {baseAudience.map((rule, index) => (
                    <li key={`base-${rule.subjectKind}-${rule.role}-${rule.groupId}-${index}`}>
                      {rule.subjectKind === "ROLE" ? `Role ${rule.role}` : `Group ${rule.groupName ?? rule.groupId}`}
                      {" "}
                      <button
                        className="btn btn-link btn-sm p-0"
                        type="button"
                        onClick={() => setBaseAudience((current) => current.filter((_, i) => i !== index))}
                      >
                        Remove
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              <div className="d-flex flex-wrap gap-2 align-items-end mb-2">
                <div>
                  <label className="form-label" htmlFor="kb-rule-kind">Add</label>
                  <select id="kb-rule-kind" className="form-select form-select-sm" value={baseRuleKind} onChange={(event) => setBaseRuleKind(event.target.value as "ROLE" | "GROUP")}>
                    <option value="ROLE">Role</option>
                    <option value="GROUP">Group</option>
                  </select>
                </div>
                {baseRuleKind === "ROLE" ? (
                  <div>
                    <label className="form-label" htmlFor="kb-rule-role">Role</label>
                    <select id="kb-rule-role" className="form-select form-select-sm" value={baseRuleRole} onChange={(event) => setBaseRuleRole(event.target.value)}>
                      {roles.map((role) => (
                        <option key={role.code} value={role.code}>{role.code}</option>
                      ))}
                    </select>
                  </div>
                ) : (
                  <div>
                    <label className="form-label" htmlFor="kb-rule-group">Group</label>
                    <select id="kb-rule-group" className="form-select form-select-sm" value={baseRuleGroupId} onChange={(event) => setBaseRuleGroupId(event.target.value)}>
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
                    if (baseRuleKind === "ROLE") {
                      if (!baseRuleRole) {
                        return;
                      }
                      setBaseAudience((current) => [...current, { subjectKind: "ROLE", role: baseRuleRole }]);
                      return;
                    }
                    if (!baseRuleGroupId) {
                      return;
                    }
                    const group = groups.find((entry) => entry.id === baseRuleGroupId);
                    setBaseAudience((current) => [...current, {
                      subjectKind: "GROUP",
                      groupId: baseRuleGroupId,
                      groupName: group?.name ?? null,
                    }]);
                  }}
                >
                  Add rule
                </button>
              </div>
              <button className="btn btn-accent btn-sm" type="button" disabled={busy} onClick={() => void persistBaseAudience()}>
                Save KB audience
              </button>
            </div>
          </section>
        ) : null}
        {selectedBase ? (
          <section className="panel" style={{ flex: "1 1 360px", minWidth: 300 }} data-knowledge-articles="true">
            <h2 className="h5">Articles · {selectedBase.name}</h2>
            <ul className="mb-3">
              {selectedBase.articles.length === 0 ? (
                <li className="text-secondary">No articles in this knowledge base yet.</li>
              ) : (
                selectedBase.articles.map((article) => (
                  <li key={article.id}>
                    <button className="btn btn-link p-0" type="button" onClick={() => editArticle(article)}>
                      {article.number} · {article.title}
                    </button>
                    <span className="text-secondary">
                      {" "}· {article.state ?? "DRAFT"}
                      {article.version ? ` v${article.version}` : ""}
                      {typeof article.viewCount === "number" ? ` · ${article.viewCount} views` : ""}
                      {article.categoryName ? ` · ${article.categoryName}` : ""}
                    </span>
                  </li>
                ))
              )}
            </ul>
            <div className="mb-2">
              <label className="form-label" htmlFor="kb-article-title">Title</label>
              <input id="kb-article-title" className="form-control" value={articleTitle} onChange={(event) => setArticleTitle(event.target.value)} />
            </div>
            <div className="mb-2">
              <label className="form-label" htmlFor="kb-article-category">Category</label>
              <select
                id="kb-article-category"
                className="form-select"
                value={articleCategoryId}
                onChange={(event) => setArticleCategoryId(event.target.value)}
              >
                <option value="">— None —</option>
                {selectedBase.categories.map((category) => (
                  <option key={category.id} value={category.id}>{category.name}</option>
                ))}
              </select>
            </div>
            <div className="mb-3">
              <label className="form-label" htmlFor="kb-article-body">Body</label>
              <textarea id="kb-article-body" className="form-control" rows={4} value={articleBody} onChange={(event) => setArticleBody(event.target.value)} />
            </div>
            {editingArticleId && articleDetail ? (
              <div className="mb-3" data-knowledge-workflow="true">
                <p className="mb-2 small">
                  State <strong>{articleDetail.state}</strong>
                  {articleDetail.version > 0 ? <> · version <strong>{articleDetail.version}</strong></> : null}
                  <> · {articleDetail.viewCount ?? 0} views · {articleDetail.helpfulCount ?? 0} helpful</>
                </p>
                <div className="d-flex flex-wrap gap-2">
                  {nextStates.map((state) => (
                    <button
                      key={state}
                      className="btn btn-outline-secondary btn-sm"
                      type="button"
                      disabled={busy}
                      data-knowledge-transition={state}
                      onClick={() => void moveArticle(state)}
                    >
                      Move to {state}
                    </button>
                  ))}
                </div>
                {articleDetail.versions && articleDetail.versions.length > 0 ? (
                  <ul className="mt-2 mb-0 small text-secondary" data-knowledge-versions="true">
                    {articleDetail.versions.map((row) => (
                      <li key={row.version}>v{row.version} · {row.title}</li>
                    ))}
                  </ul>
                ) : null}
              </div>
            ) : null}
            {editingArticleId ? (
              <div className="mb-3" data-knowledge-article-audience="true">
                <h3 className="h6">Article audience</h3>
                <p className="text-secondary small">Optional extra filter after KB audience. Empty inherits KB rules only.</p>
                {articleAudience.length === 0 ? (
                  <p className="text-secondary" data-article-audience-open="true">No extra article rules</p>
                ) : (
                  <ul data-article-audience-rules="true">
                    {articleAudience.map((rule, index) => (
                      <li key={`article-${rule.subjectKind}-${rule.role}-${rule.groupId}-${index}`}>
                        {rule.subjectKind === "ROLE" ? `Role ${rule.role}` : `Group ${rule.groupName ?? rule.groupId}`}
                        {" "}
                        <button
                          className="btn btn-link btn-sm p-0"
                          type="button"
                          onClick={() => setArticleAudience((current) => current.filter((_, i) => i !== index))}
                        >
                          Remove
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
                <div className="d-flex flex-wrap gap-2 align-items-end mb-2">
                  <div>
                    <label className="form-label" htmlFor="article-rule-kind">Add</label>
                    <select id="article-rule-kind" className="form-select form-select-sm" value={articleRuleKind} onChange={(event) => setArticleRuleKind(event.target.value as "ROLE" | "GROUP")}>
                      <option value="ROLE">Role</option>
                      <option value="GROUP">Group</option>
                    </select>
                  </div>
                  {articleRuleKind === "ROLE" ? (
                    <div>
                      <label className="form-label" htmlFor="article-rule-role">Role</label>
                      <select id="article-rule-role" className="form-select form-select-sm" value={articleRuleRole} onChange={(event) => setArticleRuleRole(event.target.value)}>
                        {roles.map((role) => (
                          <option key={role.code} value={role.code}>{role.code}</option>
                        ))}
                      </select>
                    </div>
                  ) : (
                    <div>
                      <label className="form-label" htmlFor="article-rule-group">Group</label>
                      <select id="article-rule-group" className="form-select form-select-sm" value={articleRuleGroupId} onChange={(event) => setArticleRuleGroupId(event.target.value)}>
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
                      if (articleRuleKind === "ROLE") {
                        if (!articleRuleRole) {
                          return;
                        }
                        setArticleAudience((current) => [...current, { subjectKind: "ROLE", role: articleRuleRole }]);
                        return;
                      }
                      if (!articleRuleGroupId) {
                        return;
                      }
                      const group = groups.find((entry) => entry.id === articleRuleGroupId);
                      setArticleAudience((current) => [...current, {
                        subjectKind: "GROUP",
                        groupId: articleRuleGroupId,
                        groupName: group?.name ?? null,
                      }]);
                    }}
                  >
                    Add rule
                  </button>
                </div>
                <button className="btn btn-accent btn-sm" type="button" disabled={busy} onClick={() => void persistArticleAudience()}>
                  Save article audience
                </button>
              </div>
            ) : null}
            <button className="btn btn-accent btn-sm me-2" type="button" disabled={busy} onClick={() => void persistArticle()}>
              {editingArticleId ? "Update article" : "Create article"}
            </button>
            <button
              className="btn btn-outline-secondary btn-sm"
              type="button"
              disabled={busy}
              onClick={() => {
                setEditingArticleId(null);
                setArticleDetail(null);
                setArticleAudience([]);
                setArticleTitle("");
                setArticleBody("");
                setArticleCategoryId(selectedBase.categories[0]?.id ?? "");
              }}
            >
              New
            </button>
          </section>
        ) : null}
      </div>
    </AppShell>
  );
}
