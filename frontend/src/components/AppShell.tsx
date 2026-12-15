import { useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import { Link, Navigate, useLocation } from "react-router-dom";
import { fetchApplications, fetchTables } from "../api";
import type { InstallableApp, TableSummary } from "../api";
import { useAuth } from "../auth";
import { loadCollapsed, loadFavorites, loadHistory, loadNavigatorOpen, pushHistory, saveCollapsed, saveFavorites, saveNavigatorOpen } from "../shellState";
import type { Bookmark } from "../shellState";
import { workspaceHome, workspaceLabel } from "../workspace";
import type { Workspace } from "../workspace";
import { GlobalSearch } from "./GlobalSearch";

type Module = { label: string; to: string };
type Section = { name: string; modules: Module[] };
type NavigatorTab = "all" | "favorites" | "history";

export function AppShell({ children, workspace = "work" }: { children: ReactNode; workspace?: Workspace }) {
  const { status, user, logout } = useAuth();
  const location = useLocation();
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [apps, setApps] = useState<InstallableApp[]>([]);
  const [filter, setFilter] = useState("");
  const [menuOpen, setMenuOpen] = useState(false);
  const [tab, setTab] = useState<NavigatorTab>("all");
  const owner = user ? `${user.instance.slug}:${user.username}:${workspace}` : `anonymous:${workspace}`;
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
    if (workspace === "admin") {
      fetchApplications().then(setApps).catch(() => setApps([]));
      setTables([]);
      return;
    }
    if (workspace === "studio") {
      fetchTables().then(setTables).catch(() => setTables([]));
      setApps([]);
      return;
    }
    fetchTables().then(setTables).catch(() => setTables([]));
    fetchApplications().then(setApps).catch(() => setApps([]));
  }, [user, location.pathname, workspace]);

  const sections = useMemo<Section[]>(() => {
    if (!user) {
      return [];
    }
    if (workspace === "admin") {
      if (user.role !== "ADMIN") {
        return [];
      }
      return [
        {
          name: "Admin Workspace",
          modules: [
            { label: "Overview", to: "/admin" },
            { label: "Install applications", to: "/admin" },
            { label: "Portal designer", to: "/admin/portal" },
            { label: "Journey designer", to: "/admin/journeys" },
          ],
        },
        {
          name: "User Administration",
          modules: [
            { label: "Users", to: "/people" },
            { label: "Groups", to: "/groups" },
          ],
        },
        {
          name: "Instance settings",
          modules: [
            { label: "System Properties", to: "/properties" },
            { label: "Single sign-on", to: "/sign-on" },
            { label: "Scheduled Jobs", to: "/jobs" },
            { label: "Outbound Integration", to: "/integration" },
            { label: "API keys", to: "/api-keys" },
            { label: "Reports", to: "/reports" },
          ],
        },
      ];
    }
    if (workspace === "studio") {
      if (user.role !== "ADMIN") {
        return [];
      }
      const dictionary: Module[] = [
        { label: "Studio home", to: "/studio" },
        { label: "Tables", to: "/tables" },
        { label: "Create New", to: "/tables/new" },
      ];
      const byApplication = new Map<string, Module[]>();
      for (const table of tables) {
        const modules = byApplication.get(table.applicationName) ?? [];
        modules.push({ label: table.label, to: `/studio/tables/${table.id}` });
        byApplication.set(table.applicationName, modules);
      }
      const result: Section[] = [{ name: "Dictionary", modules: dictionary }];
      for (const [name, modules] of byApplication) {
        result.push({ name, modules });
      }
      return result;
    }
    const installed = apps
      .filter((app) => app.installed && app.licensed && (app.code === "HRSD" || app.code === "PAYR" || app.code === "HRIS"))
      .map((app) => ({
        label: app.name,
        to: app.code === "PAYR" ? "/apps/payroll" : app.code === "HRIS" ? "/apps/hris" : "/apps/hrsd",
      }));
    const result: Section[] = [
      {
        name: "Self-Service",
        modules: [
          { label: "Employee Center", to: "/portal" },
          { label: "Home", to: "/home" },
          { label: "Service Catalog", to: "/catalog" },
          { label: "Inbox", to: "/inbox" },
          { label: "Password", to: "/password" },
          { label: "Authenticator", to: "/mfa" },
          ...installed,
        ],
      },
    ];
    const byApplication = new Map<string, Module[]>();
    for (const table of tables) {
      const modules = byApplication.get(table.applicationName) ?? [];
      modules.push({ label: table.label, to: `/tables/${table.id}` });
      byApplication.set(table.applicationName, modules);
    }
    for (const [name, modules] of byApplication) {
      result.push({ name, modules });
    }
    return result;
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

  const query = filter.trim().toLowerCase();
  const visible = useMemo(
    () => sections
      .map((section) => ({
        ...section,
        modules: section.modules.filter((module) => `${section.name} ${module.label}`.toLowerCase().includes(query)),
      }))
      .filter((section) => section.modules.length > 0),
    [query, sections],
  );

  const favoriteTargets = new Set(favorites.map((item) => item.to));

  function toggleFavorite(module: Module) {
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

  function renderLink(module: Module, key: string) {
    const starred = favoriteTargets.has(module.to);
    return (
      <li key={key}>
        <Link className={location.pathname === module.to ? "is-active" : undefined} to={module.to}>
          {module.label}
        </Link>
        <button
          className={starred ? "sn-star is-on" : "sn-star"}
          type="button"
          aria-label={starred ? `Remove ${module.label} from favorites` : `Add ${module.label} to favorites`}
          aria-pressed={starred}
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
        <Link className="sn-logo" to={home}>Platform</Link>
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
          <nav className="sn-nav" aria-label="Application navigator">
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
                />
                {visible.map((section) => {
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
