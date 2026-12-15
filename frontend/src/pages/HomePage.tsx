import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchApplications } from "../api";
import type { InstallableApp } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

type Shortcut = {
  label: string;
  detail: string;
  to: string;
};

function openPathFor(app: InstallableApp): string | null {
  if (!(app.installed && app.licensed)) {
    return null;
  }
  if (app.code === "HRSD") {
    return "/apps/hrsd";
  }
  if (app.code === "PAYR") {
    return "/apps/payroll";
  }
  if (app.code === "HRIS") {
    return "/apps/hris";
  }
  if (app.code === "ECENT") {
    return "/portal";
  }
  return null;
}

export function HomePage() {
  const { user } = useAuth();
  const [apps, setApps] = useState<InstallableApp[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!user) {
      return;
    }
    fetchApplications()
      .then(setApps)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load applications"));
  }, [user]);

  const admin = user?.role === "ADMIN";
  const firstName = (user?.displayName ?? "").trim().split(/\s+/)[0] || "there";

  const shortcuts = useMemo<Shortcut[]>(() => {
    const items: Shortcut[] = [
      { label: "Employee Center", detail: "Requests, topics, and self-service", to: "/portal" },
      { label: "Service Catalog", detail: "Browse and submit catalog items", to: "/catalog" },
      { label: "Inbox", detail: "Approvals and notifications", to: "/inbox" },
    ];
    if (apps?.some((app) => app.code === "PAYR" && app.installed && app.licensed)) {
      items.unshift({ label: "Payroll engine", detail: "Pay periods and earning codes", to: "/apps/payroll" });
    }
    if (apps?.some((app) => app.code === "HRIS" && app.installed && app.licensed)) {
      items.unshift({ label: "HRIS connectors", detail: "Sync conflicts and connectors", to: "/apps/hris" });
    }
    if (apps?.some((app) => app.code === "HRSD" && app.installed && app.licensed)) {
      items.unshift({ label: "HR Service Delivery", detail: "Cases, letters, and agent work", to: "/apps/hrsd" });
    }
    return items;
  }, [apps]);

  const readyApps = useMemo(
    () => (apps ?? []).filter((app) => app.installed && app.licensed),
    [apps],
  );
  const otherApps = useMemo(
    () => (apps ?? []).filter((app) => !(app.installed && app.licensed)),
    [apps],
  );

  return (
    <AppShell workspace="work">
      <div className="home-page">
        <header className="home-hero">
          <div>
            <p className="eyebrow">Work</p>
            <h1>Good day, {firstName}</h1>
            <p className="text-secondary mb-0">
              {user?.instance.name}
              {admin ? " · day-to-day work lives here; install and people stay in Admin, tables in Studio." : " · applications your admin has made available."}
            </p>
          </div>
          {admin ? (
            <div className="home-hero-actions">
              <Link className="btn btn-outline-secondary btn-sm" to="/admin">Admin</Link>
              <Link className="btn btn-outline-secondary btn-sm" to="/studio">Studio</Link>
            </div>
          ) : null}
        </header>

        {error ? <div className="alert alert-danger">{error}</div> : null}

        {!apps && !error ? <p className="page-status">Loading your workspace…</p> : null}

        {apps ? (
          <>
            <section className="home-section" aria-labelledby="home-shortcuts">
              <div className="home-section-head">
                <h2 id="home-shortcuts">Quick start</h2>
                <p>Jump to the screens you use most.</p>
              </div>
              <ul className="home-shortcut-grid">
                {shortcuts.map((item) => (
                  <li key={item.to}>
                    <Link className="home-shortcut" to={item.to}>
                      <strong>{item.label}</strong>
                      <span>{item.detail}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>

            <section className="home-section" aria-labelledby="home-apps">
              <div className="home-section-head">
                <h2 id="home-apps">Installed applications</h2>
                <p>{readyApps.length === 0 ? "Nothing is ready to open yet." : "Open an installed product for this instance."}</p>
              </div>
              {readyApps.length === 0 ? (
                <div className="home-empty">
                  <p className="mb-2">
                    {admin
                      ? "Install an application from Admin Workspace, then return here to open it."
                      : "Ask your admin to install an application for this instance."}
                  </p>
                  {admin ? <Link className="btn btn-accent btn-sm" to="/admin">Go to Admin</Link> : null}
                </div>
              ) : (
                <ul className="home-app-grid">
                  {readyApps.map((app) => {
                    const path = openPathFor(app);
                    return (
                      <li key={app.code} className="home-app-card">
                        <div className="home-app-mark" aria-hidden="true">{app.code.slice(0, 2)}</div>
                        <div className="home-app-copy">
                          <h3>{app.name}</h3>
                          <p>{app.description}</p>
                        </div>
                        <div className="home-app-actions">
                          {path ? (
                            <Link className="btn btn-accent btn-sm" to={path}>Open</Link>
                          ) : (
                            <span className="status-pill hr-state-open">Installed</span>
                          )}
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>

            {admin && otherApps.length > 0 ? (
              <section className="home-section home-section-muted" aria-labelledby="home-other">
                <div className="home-section-head">
                  <h2 id="home-other">Not ready on this instance</h2>
                  <p>Install or enable these from Admin Workspace.</p>
                </div>
                <ul className="home-other-list">
                  {otherApps.map((app) => (
                    <li key={app.code}>
                      <div>
                        <strong>{app.name}</strong>
                        <span className="text-secondary"> · {app.description}</span>
                      </div>
                      <span className="status-pill">
                        {!app.installed ? "Not installed" : !app.licensed ? "Turned off" : "Unavailable"}
                      </span>
                    </li>
                  ))}
                </ul>
                <Link className="btn btn-outline-secondary btn-sm" to="/admin">Manage in Admin</Link>
              </section>
            ) : null}
          </>
        ) : null}
      </div>
    </AppShell>
  );
}
