import { useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import { Link, Navigate, useLocation } from "react-router-dom";
import { fetchApplications, fetchBranding, fetchTables } from "../api";
import type { InstallableApp, InstanceBranding, TableSummary } from "../api";
import { useAuth } from "../auth";
import { applyBrandingToDocument, defaultBranding } from "../branding";
import { allMenuFindsCoreTargets, buildNavigatorSections, filterNavigatorSections } from "../navigatorCatalog";
import type { NavigatorModule } from "../navigatorCatalog";
import { loadCollapsed, loadFavorites, loadHistory, loadNavigatorOpen, pushHistory, saveCollapsed, saveFavorites, saveNavigatorOpen } from "../shellState";
import type { Bookmark } from "../shellState";
import { workspaceHome, workspaceLabel } from "../workspace";
import type { Workspace } from "../workspace";
import { GlobalSearch } from "./GlobalSearch";

type NavigatorTab = "all" | "favorites" | "history";

export function AppShell({ children, workspace = "work" }: { children: ReactNode; workspace?: Workspace }) {
  const { status, user, logout } = useAuth();
  const location = useLocation();
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [apps, setApps] = useState<InstallableApp[]>([]);
  const [branding, setBranding] = useState<InstanceBranding>(() => defaultBranding());
  const [filter, setFilter] = useState("");
  const [menuOpen, setMenuOpen] = useState(false);
  const [tab, setTab] = useState<NavigatorTab>("all");
  const owner = user ? `${user.instance.slug}:${user.username}` : "anonymous";
  const [favorites, setFavorites] = useState<Bookmark[]>(() => loadFavorites(owner));
  const [history, setHistory] = useState<Bookmark[]>(() => loadHistory(owner));
  const [collapsed, setCollapsed] = useState<string[]>(() => loadCollapsed(owner));
  const [navigatorOpen, setNavigatorOpen] = useState<boolean>(() => loadNavigatorOpen(owner));

  useEffect(() => {
    setFavorites(loadFavorites(owner));
    setHistory(loadHistory(owner));
    setCollapsed(loadCollapsed(owner));
    setNavigatorOpen(loadNavigatorOpen(owner));
  }, [owner]);

  useEffect(() => {
    if (!user) {
      return;
    }
    // All-menu needs tables + apps in every workspace so Catalog, Incidents, and People stay findable.
    fetchTables().then(setTables).catch(() => setTables([]));
    fetchApplications().then(setApps).catch(() => setApps([]));
    fetchBranding()
      .then((next) => {
        setBranding(next);
        applyBrandingToDocument(next);
      })
      .catch(() => {
        const fallback = defaultBranding();
        setBranding(fallback);
        applyBrandingToDocument(fallback);
      });
  }, [user, location.pathname, workspace]);

  const sections = useMemo(() => {
    if (!user) {
      return [];
    }
    return buildNavigatorSections(workspace, user, tables, apps);
  }, [apps, tables, user, workspace]);

  const flat = useMemo(
    () => sections.flatMap((section) => section.modules.map((module) => ({ ...module, section: section.name }))),
    [sections],
  );

  useEffect(() => {
    const match = flat.find((module) => module.to === location.pathname);
    if (match && user) {
      setHistory(pushHistory(owner, { to: match.to, label: match.label }));
    }
  }, [flat, location.pathname, owner, user]);

  const visible = useMemo(() => filterNavigatorSections(sections, filter), [filter, sections]);
  const coreTargets = useMemo(() => allMenuFindsCoreTargets(sections), [sections]);
  const favoriteTargets = new Set(favorites.map((item) => item.to));

  function toggleFavorite(module: NavigatorModule) {
    const next = favoriteTargets.has(module.to)
      ? favorites.filter((item) => item.to !== module.to)
      : [...favorites, { to: module.to, label: module.label }];
    setFavorites(next);
    saveFavorites(owner, next);
  }

  function toggleSection(name: string) {
    const next = collapsed.includes(name) ? collapsed.filter((item) => item !== name) : [...collapsed, name];
    setCollapsed(next);
    saveCollapsed(owner, next);
  }

  function toggleNavigator() {
    const next = !navigatorOpen;
    setNavigatorOpen(next);
    saveNavigatorOpen(owner, next);
  }

  function renderLink(module: NavigatorModule, key: string) {
    const starred = favoriteTargets.has(module.to);
    return (
      <li key={key}>
        <Link className={location.pathname === module.to ? "is-active" : undefined} to={module.to} data-nav-module={module.label}>
          {module.label}
        </Link>
        <button
          className={starred ? "sn-star is-on" : "sn-star"}
          type="button"
          aria-label={starred ? `Remove ${module.label} from favorites` : `Add ${module.label} to favorites`}
          aria-pressed={starred}
          data-nav-favorite={module.label}
          onClick={() => toggleFavorite(module)}
        >
          {starred ? "★" : "☆"}
        </button>
      </li>
    );
  }

  if (status === "checking") {
    return <p className="page-status">Loading…</p>;
  }

  if (status === "anonymous" || !user) {
    return <Navigate to="/login" replace />;
  }

  if ((workspace === "admin" || workspace === "studio") && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  const home = workspaceHome(workspace);

  return (
    <div className={`sn-frame sn-workspace-${workspace}`}>
      <header className="sn-banner">
        <button className="sn-toggle" type="button" aria-label="Toggle the application navigator" aria-expanded={navigatorOpen} onClick={toggleNavigator}>
          <span />
          <span />
          <span />
        </button>
        <Link className="sn-logo" to={home} data-brand-logo="true">{branding.logoText || "Nexora"}</Link>
        <span className="sn-instance">{user.instance.name}</span>
        <span className="sn-workspace-label" aria-label="Current workspace">{workspaceLabel(workspace)}</span>
        <GlobalSearch modules={flat} />
        <div className="sn-banner-links">
          {user.role === "ADMIN" ? (
            <>
              <Link className={workspace === "work" ? "is-active" : undefined} to="/home">Work</Link>
              <Link className={workspace === "admin" ? "is-active" : undefined} to="/admin">Admin</Link>
              <Link className={workspace === "studio" ? "is-active" : undefined} to="/studio">Studio</Link>
            </>
          ) : (
            <>
              <Link to="/portal">Employee Center</Link>
              <Link to="/inbox">Inbox</Link>
            </>
          )}
        </div>
        <div className="sn-user">
          <button className="sn-user-button" type="button" aria-expanded={menuOpen} onClick={() => setMenuOpen((open) => !open)}>
            <span className="sn-avatar" aria-hidden="true">{user.displayName.slice(0, 1).toUpperCase()}</span>
            {user.displayName}
          </button>
          {menuOpen ? (
            <div className="sn-menu">
              <p>{user.username}</p>
              <p>{user.instance.slug}</p>
              <button
                type="button"
                onClick={() => {
                  setMenuOpen(false);
                  void logout();
                }}
              >
                Log out
              </button>
            </div>
          ) : null}
        </div>
      </header>
      <div className="sn-body">
        {navigatorOpen ? (
          <nav
            className="sn-nav"
            aria-label="Application navigator"
            data-nav-ready="true"
            data-nav-has-catalog={coreTargets.catalog ? "true" : "false"}
            data-nav-has-people={coreTargets.people ? "true" : "false"}
            data-nav-has-incidents={coreTargets.incidents ? "true" : "false"}
          >
            <div className="sn-nav-tabs" role="tablist">
              {(["all", "favorites", "history"] as NavigatorTab[]).map((name) => (
                <button key={name} type="button" role="tab" aria-selected={tab === name} className={tab === name ? "is-active" : undefined} onClick={() => setTab(name)}>
                  {name === "all" ? "All" : name === "favorites" ? "Favorites" : "History"}
                </button>
              ))}
            </div>
            {tab === "all" ? (
              <>
                <input
                  className="sn-filter"
                  placeholder="Filter navigator"
                  value={filter}
                  onChange={(event) => setFilter(event.target.value)}
                  aria-label="Filter navigator"
                  data-nav-filter="true"
                />
                {visible.map((section) => {
                  const query = filter.trim();
                  const closed = query === "" && collapsed.includes(section.name);
                  return (
                    <section key={section.name}>
                      <h2>
                        <button type="button" aria-expanded={!closed} onClick={() => toggleSection(section.name)}>
                          <span className="sn-chevron">{closed ? "▸" : "▾"}</span>
                          {section.name}
                        </button>
                      </h2>
                      {closed ? null : <ul>{section.modules.map((module) => renderLink(module, `${section.name}-${module.to}-${module.label}`))}</ul>}
                    </section>
                  );
                })}
              </>
            ) : null}
            {tab === "favorites" ? (
              favorites.length === 0
                ? <p className="sn-nav-empty">Select ☆ beside a module to keep it here.</p>
                : <ul>{favorites.map((module) => renderLink(module, `favorite-${module.to}`))}</ul>
            ) : null}
            {tab === "history" ? (
              history.length === 0
                ? <p className="sn-nav-empty">Modules you open appear here.</p>
                : <ul>{history.map((module) => renderLink(module, `history-${module.to}`))}</ul>
            ) : null}
          </nav>
        ) : null}
        <main className="sn-content">{children}</main>
      </div>
    </div>
  );
}
