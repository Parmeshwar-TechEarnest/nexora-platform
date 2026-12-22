import { useEffect, useMemo, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import {
  fetchApprovals,
  fetchCatalogs,
  fetchNotifications,
  fetchPortalLayout,
  fetchPublishedKnowledge,
  fetchRecords,
  fetchTables,
  recordKnowledgeView,
  submitKnowledgeFeedback,
} from "../api";
import type {
  Approval,
  CatalogItemSummary,
  DataRecord,
  NotificationMessage,
  PortalPageLayout,
  PortalSection,
  PublishedKnowledgeArticle,
  ServiceCatalog,
} from "../api";
import { useAuth } from "../auth";
import { CatalogItemForm } from "../components/CatalogItemForm";
import { MyHrSummary } from "../components/MyHrSummary";

type RequestRow = { id: string; number: string; summary: string; state: string; openedAt: string };
type PortalKnowledgeArticle = {
  id: string;
  number: string;
  title: string;
  body: string;
  topic: string;
  version?: number;
  viewCount?: number;
  helpfulCount?: number;
  notHelpfulCount?: number;
  myFeedback?: boolean | null;
};

const TOPIC_ORDER = ["Benefits", "Payroll", "Life events", "Workplace"];
const ASIDE_KINDS = new Set(["Requests", "Approvals", "Notifications"]);
const FALLBACK_ASIDE: PortalSection[] = [
  { id: "r", kind: "Requests", title: "My requests", body: "", sortOrder: 110 },
  { id: "a", kind: "Approvals", title: "Approvals", body: "", sortOrder: 120 },
  { id: "n", kind: "Notifications", title: "Notifications", body: "", sortOrder: 130 },
];
const FALLBACK_PAGES: PortalPageLayout[] = [
  {
    id: "fallback-home",
    title: "Home",
    slug: "home",
    navLabel: "Home",
    sortOrder: 10,
    sections: [
      { id: "t", kind: "Topics", title: "Browse by topic", body: "", sortOrder: 10 },
      { id: "c", kind: "Catalog", title: "More services", body: "", sortOrder: 20 },
      { id: "k", kind: "Knowledge", title: "Help articles", body: "", sortOrder: 30 },
      ...FALLBACK_ASIDE,
    ],
  },
  {
    id: "fallback-my-hr",
    title: "My HR",
    slug: "my-hr",
    navLabel: "My HR",
    sortOrder: 20,
    sections: [
      { id: "m", kind: "My HR", title: "My HR", body: "", sortOrder: 10 },
      ...FALLBACK_ASIDE.map((section) => ({ ...section, id: `my-${section.id}` })),
    ],
  },
];

export function PortalPage() {
  const { status, user, logout } = useAuth();
  const [catalogs, setCatalogs] = useState<ServiceCatalog[] | null>(null);
  const [pages, setPages] = useState<PortalPageLayout[]>(FALLBACK_PAGES);
  const [requests, setRequests] = useState<RequestRow[]>([]);
  const [requestTable, setRequestTable] = useState<string | null>(null);
  const [articles, setArticles] = useState<PortalKnowledgeArticle[]>([]);
  const [openArticle, setOpenArticle] = useState<string | null>(null);
  const [approvals, setApprovals] = useState<Approval[]>([]);
  const [notifications, setNotifications] = useState<NotificationMessage[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [topic, setTopic] = useState<string | null>(null);
  const [item, setItem] = useState<CatalogItemSummary | null>(null);
  const [slug, setSlug] = useState("home");
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (!user) {
      return;
    }
    fetchPortalLayout()
      .then((layout) => {
        if (layout.pages.length > 0) {
          setPages(layout.pages);
          setSlug((current) => (layout.pages.some((page) => page.slug === current) ? current : layout.pages[0].slug));
        }
      })
      .catch(() => setPages(FALLBACK_PAGES));
    fetchCatalogs()
      .then(setCatalogs)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load the catalog"));
    fetchApprovals().then(setApprovals).catch(() => setApprovals([]));
    fetchNotifications().then(setNotifications).catch(() => setNotifications([]));
    fetchPublishedKnowledge()
      .then((rows: PublishedKnowledgeArticle[]) => {
        setArticles(rows.map((row) => ({
          id: row.id,
          number: row.number,
          title: row.title,
          body: row.body,
          topic: row.categoryName ?? row.knowledgeBaseName,
          version: row.version,
          viewCount: row.viewCount,
          helpfulCount: row.helpfulCount,
          notHelpfulCount: row.notHelpfulCount,
          myFeedback: row.myFeedback,
        })));
      })
      .catch(() => setArticles([]));
    fetchTables()
      .then(async (tables) => {
        const table = tables.find((candidate) => candidate.label === "Request" && candidate.applicationName === "Service Catalog");
        if (table) {
          setRequestTable(table.id);
          const rows = await fetchRecords(table.id);
          setRequests(rows.map(toRequest).sort((a, b) => b.openedAt.localeCompare(a.openedAt)));
        }
      })
      .catch(() => setRequests([]));
  }, [user, item]);

  const activePage = useMemo(
    () => pages.find((page) => page.slug === slug) ?? pages[0] ?? FALLBACK_PAGES[0],
    [pages, slug],
  );

  const needle = query.trim().toLowerCase();
  const matchedItems = useMemo(() => {
    const rows: CatalogItemSummary[] = [];
    for (const catalog of catalogs ?? []) {
      for (const entry of catalog.items) {
        const haystack = `${catalog.name} ${entry.name} ${entry.detail} ${entry.topic ?? ""}`.toLowerCase();
        if (needle && !haystack.includes(needle)) {
          continue;
        }
        rows.push(entry);
      }
    }
    return rows;
  }, [catalogs, needle]);

  const topics = useMemo(() => {
    const counts = new Map<string, number>();
    for (const entry of matchedItems) {
      const name = entry.topic?.trim();
      if (!name) {
        continue;
      }
      counts.set(name, (counts.get(name) ?? 0) + 1);
    }
    const ordered = TOPIC_ORDER.filter((name) => counts.has(name));
    const extras = [...counts.keys()].filter((name) => !TOPIC_ORDER.includes(name)).sort((a, b) => a.localeCompare(b));
    return [...ordered, ...extras].map((name) => ({ name, count: counts.get(name) ?? 0 }));
  }, [matchedItems]);

  const topicItems = useMemo(
    () => (topic ? matchedItems.filter((entry) => entry.topic === topic) : []),
    [matchedItems, topic],
  );

  const matchedArticles = useMemo(() => {
    return articles.filter((article) => {
      if (topic && article.topic !== topic) {
        return false;
      }
      if (!needle) {
        return Boolean(topic);
      }
      return `${article.title} ${article.body} ${article.topic}`.toLowerCase().includes(needle);
    });
  }, [articles, needle, topic]);

  const untopicCatalogs = useMemo(
    () => (catalogs ?? [])
      .map((catalog) => ({
        ...catalog,
        items: catalog.items.filter((entry) => {
          if (entry.topic?.trim()) {
            return false;
          }
          if (!needle) {
            return true;
          }
          return `${catalog.name} ${entry.name} ${entry.detail}`.toLowerCase().includes(needle);
        }),
      }))
      .filter((catalog) => catalog.items.length > 0),
    [catalogs, needle],
  );

  const articleCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const article of articles) {
      if (!article.topic) {
        continue;
      }
      counts.set(article.topic, (counts.get(article.topic) ?? 0) + 1);
    }
    return counts;
  }, [articles]);

  if (status === "checking") {
    return <p className="page-status">Loading…</p>;
  }
  if (status === "anonymous" || !user) {
    return <Navigate to="/login" replace />;
  }

  const pending = approvals.filter((approval) => approval.decision === "PENDING");
  const firstName = user.displayName.split(" ")[0];
  const open = requests.filter((row) => row.state !== "Closed");
  const empty = matchedItems.length === 0 && untopicCatalogs.length === 0 && matchedArticles.length === 0;
  const mainSections = activePage.sections.filter((section) => !ASIDE_KINDS.has(section.kind));
  const asideSections = activePage.sections.filter((section) => ASIDE_KINDS.has(section.kind));
  const showSearch = mainSections.some((section) => ["Topics", "Catalog", "Knowledge"].includes(section.kind));

  function goPage(next: string) {
    setSlug(next);
    setItem(null);
    setTopic(null);
    setOpenArticle(null);
    if (next !== "home") {
      setQuery("");
    }
  }

  function renderSection(section: PortalSection) {
    const heading = section.title || section.kind;
    switch (section.kind) {
      case "Announcement":
        return (
          <section className="portal-section" key={section.id}>
            {heading ? <h2>{heading}</h2> : null}
            {section.body ? <p className="mb-0">{section.body}</p> : null}
          </section>
        );
      case "My HR":
        return (
          <section className="portal-section" key={section.id} aria-label={heading || "My HR"}>
            <MyHrSummary />
          </section>
        );
      case "Topics":
        if (item) {
          return null;
        }
        if (topic) {
          return (
            <section className="portal-section" key={section.id}>
              <div className="d-flex align-items-center gap-2 mb-2">
                <button className="btn btn-link p-0" type="button" onClick={() => { setTopic(null); setOpenArticle(null); }}>All topics</button>
                <span className="text-secondary">/</span>
                <h2 className="mb-0">{topic}</h2>
              </div>
              <div className="portal-tiles">
                {topicItems.map((entry) => (
                  <button className="portal-tile" type="button" key={entry.id} onClick={() => setItem(entry)}>
                    <span className="portal-tile-mark" aria-hidden="true">{entry.name.slice(0, 1).toUpperCase()}</span>
                    <span className="portal-tile-name">{entry.name}</span>
                    <span className="portal-tile-detail">{entry.detail}</span>
                  </button>
                ))}
              </div>
            </section>
          );
        }
        if (needle || topics.length === 0) {
          return null;
        }
        return (
          <section className="portal-section" key={section.id}>
            <h2>{heading}</h2>
            <div className="portal-tiles">
              {topics.map((entry) => {
                const help = articleCounts.get(entry.name) ?? 0;
                return (
                  <button className="portal-tile" type="button" key={entry.name} onClick={() => { setTopic(entry.name); setOpenArticle(null); }}>
                    <span className="portal-tile-mark" aria-hidden="true">{entry.name.slice(0, 1).toUpperCase()}</span>
                    <span className="portal-tile-name">{entry.name}</span>
                    <span className="portal-tile-detail">
                      {entry.count} {entry.count === 1 ? "service" : "services"}
                      {help > 0 ? ` · ${help} ${help === 1 ? "article" : "articles"}` : ""}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>
        );
      case "Catalog":
        if (item || topic) {
          return null;
        }
        if (needle) {
          if (matchedItems.length === 0) {
            return null;
          }
          return (
            <section className="portal-section" key={section.id}>
              <h2>{heading === "More services" ? "Services" : heading}</h2>
              <div className="portal-tiles">
                {matchedItems.map((entry) => (
                  <button className="portal-tile" type="button" key={entry.id} onClick={() => setItem(entry)}>
                    <span className="portal-tile-mark" aria-hidden="true">{entry.name.slice(0, 1).toUpperCase()}</span>
                    <span className="portal-tile-name">{entry.name}</span>
                    <span className="portal-tile-detail">{entry.topic ? `${entry.topic} — ${entry.detail}` : entry.detail}</span>
                  </button>
                ))}
              </div>
            </section>
          );
        }
        return (
          <div key={section.id}>
            {untopicCatalogs.map((catalog) => (
              <section className="portal-section" key={catalog.id}>
                <h2>{catalog.name}</h2>
                <div className="portal-tiles">
                  {catalog.items.map((entry) => (
                    <button className="portal-tile" type="button" key={entry.id} onClick={() => setItem(entry)}>
                      <span className="portal-tile-mark" aria-hidden="true">{entry.name.slice(0, 1).toUpperCase()}</span>
                      <span className="portal-tile-name">{entry.name}</span>
                      <span className="portal-tile-detail">{entry.detail}</span>
                    </button>
                  ))}
                </div>
              </section>
            ))}
          </div>
        );
      case "Knowledge":
        if (item || matchedArticles.length === 0) {
          return null;
        }
        if (!topic && !needle) {
          return null;
        }
        return (
          <section className="portal-section" key={section.id} aria-label={heading}>
            <h2>{heading} <span className="sn-count">{matchedArticles.length}</span></h2>
            <ul className="portal-card mb-0">
              {matchedArticles.map((article) => (
                <li key={article.id}>
                  <button
                    type="button"
                    className="portal-article-toggle"
                    aria-expanded={openArticle === article.id}
                    onClick={() => {
                      const next = openArticle === article.id ? null : article.id;
                      setOpenArticle(next);
                      if (next) {
                        void recordKnowledgeView(article.id)
                          .then((updated) => {
                            setArticles((current) => current.map((row) => (row.id === updated.id ? {
                              ...row,
                              viewCount: updated.viewCount,
                              helpfulCount: updated.helpfulCount,
                              notHelpfulCount: updated.notHelpfulCount,
                              myFeedback: updated.myFeedback,
                              body: updated.body,
                              version: updated.version,
                            } : row)));
                          })
                          .catch(() => undefined);
                      }
                    }}
                  >
                    <strong>{article.title}</strong>
                    <span className="portal-request-summary">
                      {article.topic && !topic ? `${article.topic} · ${article.number}` : article.number}
                    </span>
                  </button>
                  {openArticle === article.id ? (
                    <div className="portal-article-body" data-published-knowledge="true">
                      <p className="mb-2">{article.body}</p>
                      <p className="text-secondary small mb-2">
                        {article.version ? `Version ${article.version} · ` : null}
                        {article.viewCount ?? 0} views · {article.helpfulCount ?? 0} helpful
                      </p>
                      <div className="d-flex flex-wrap gap-2" data-knowledge-feedback="true">
                        <button
                          className={`btn btn-sm ${article.myFeedback === true ? "btn-accent" : "btn-outline-secondary"}`}
                          type="button"
                          onClick={() => {
                            void submitKnowledgeFeedback(article.id, true)
                              .then((updated) => {
                                setArticles((current) => current.map((row) => (row.id === updated.id ? {
                                  ...row,
                                  helpfulCount: updated.helpfulCount,
                                  notHelpfulCount: updated.notHelpfulCount,
                                  myFeedback: updated.myFeedback,
                                  viewCount: updated.viewCount,
                                } : row)));
                              })
                              .catch(() => undefined);
                          }}
                        >
                          Helpful
                        </button>
                        <button
                          className={`btn btn-sm ${article.myFeedback === false ? "btn-accent" : "btn-outline-secondary"}`}
                          type="button"
                          onClick={() => {
                            void submitKnowledgeFeedback(article.id, false)
                              .then((updated) => {
                                setArticles((current) => current.map((row) => (row.id === updated.id ? {
                                  ...row,
                                  helpfulCount: updated.helpfulCount,
                                  notHelpfulCount: updated.notHelpfulCount,
                                  myFeedback: updated.myFeedback,
                                  viewCount: updated.viewCount,
                                } : row)));
                              })
                              .catch(() => undefined);
                          }}
                        >
                          Not helpful
                        </button>
                      </div>
                    </div>
                  ) : null}
                </li>
              ))}
            </ul>
          </section>
        );
      case "Requests":
        return (
          <section className="portal-card" key={section.id}>
            <h2>{heading} <span className="sn-count">{open.length}</span></h2>
            {requests.length === 0 ? <p className="text-secondary mb-0">You have no requests yet.</p> : (
              <ul>
                {requests.slice(0, 5).map((row) => (
                  <li key={row.id}>
                    {requestTable ? <Link to={`/tables/${requestTable}?open=${row.id}`}>{row.number}</Link> : row.number}
                    <span className="portal-request-summary">{row.summary}</span>
                    <span className="status-pill">{row.state}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        );
      case "Approvals":
        return (
          <section className="portal-card" key={section.id}>
            <h2>{heading} {pending.length > 0 ? <span className="portal-badge">{pending.length}</span> : null}</h2>
            {pending.length === 0 ? <p className="text-secondary mb-0">Nothing is waiting for you.</p> : (
              <p className="mb-0"><Link to="/inbox">{pending.length} {pending.length === 1 ? "approval needs" : "approvals need"} your decision</Link></p>
            )}
          </section>
        );
      case "Notifications":
        return (
          <section className="portal-card" key={section.id}>
            <h2>{heading}</h2>
            {notifications.length === 0 ? <p className="text-secondary mb-0">No notifications yet.</p> : (
              <ul>
                {notifications.slice(0, 3).map((message) => (
                  <li key={message.id}>
                    <strong>{message.subject}</strong>
                    <span className="portal-request-summary">{message.body}</span>
                    <span className="text-secondary">
                      {message.emailedAt ? "Emailed" : "In-app only"}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        );
      default:
        return null;
    }
  }

  return (
    <div className="portal">
      <header className="portal-header">
        <Link
          className="portal-brand"
          to="/portal"
          onClick={() => goPage(pages[0]?.slug ?? "home")}
        >
          Employee Center
        </Link>
        <span className="portal-instance">{user.instance.name}</span>
        <nav className="portal-nav" aria-label="Employee Center">
          {pages.map((page) => (
            <button
              key={page.id}
              type="button"
              className={slug === page.slug ? "is-active" : undefined}
              onClick={() => goPage(page.slug)}
            >
              {page.navLabel || page.title}
            </button>
          ))}
          <Link to="/inbox">Approvals{pending.length > 0 ? <span className="portal-badge">{pending.length}</span> : null}</Link>
          <Link to="/attendance">Attendance &amp; Leave</Link>
          <Link to="/catalog">Service catalog</Link>
        </nav>
        <div className="sn-user portal-user">
          <button className="sn-user-button" type="button" aria-expanded={menuOpen} onClick={() => setMenuOpen((value) => !value)}>
            <span className="sn-avatar" aria-hidden="true">{user.displayName.slice(0, 1).toUpperCase()}</span>
            {user.displayName}
          </button>
          {menuOpen ? (
            <div className="sn-menu">
              <p>{user.username}</p>
              <Link to="/home" className="portal-menu-link">Open workspace</Link>
              <button type="button" onClick={() => void logout()}>Log out</button>
            </div>
          ) : null}
        </div>
      </header>
      {showSearch ? (
        <section className="portal-hero">
          <h1>Hi {firstName}, how can we help?</h1>
          <input
            className="portal-search"
            type="search"
            placeholder="Search services and HR articles"
            aria-label="Search services and HR articles"
            value={query}
            onChange={(event) => {
              setQuery(event.target.value);
              setItem(null);
              setTopic(null);
              setOpenArticle(null);
            }}
          />
        </section>
      ) : (
        <section className="portal-hero">
          <h1>{activePage.title}</h1>
          {activePage.slug === "my-hr" ? (
            <p className="portal-hero-note mb-0">Your profile, job history, cases, and letters</p>
          ) : null}
        </section>
      )}
      <main className="portal-main">
        <div className="portal-column">
          {error ? <div className="alert alert-danger">{error}</div> : null}
          {item ? (
            <CatalogItemForm
              key={item.id}
              item={item}
              backLabel={topic ? `Back to ${topic}` : "Back to the catalog"}
              onBack={() => setItem(null)}
            />
          ) : (
            <>
              {showSearch && catalogs && empty ? (
                <section className="empty-panel">
                  <h2 className="h5">{needle ? "Nothing matches your search" : "No catalog items yet"}</h2>
                  <p className="mb-0 text-secondary">{needle ? "Try another word." : "An installed application has not published a catalog item."}</p>
                </section>
              ) : null}
              {mainSections.map((section) => renderSection(section))}
            </>
          )}
        </div>
        {asideSections.length > 0 ? (
          <aside className="portal-side">
            {asideSections.map((section) => renderSection(section))}
          </aside>
        ) : null}
      </main>
    </div>
  );
}

function toRequest(record: DataRecord): RequestRow {
  return {
    id: record.id,
    number: record.values.number || record.id.slice(0, 8),
    summary: record.values.short_description ?? "",
    state: record.values.state ?? "",
    openedAt: record.values.opened_at || record.createdAt,
  };
}
