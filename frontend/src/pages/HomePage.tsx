import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { fetchApplications } from "../api";
import type { InstallableApp } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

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

  return (
    <AppShell workspace="work">
      <div className="page-heading">
        <div>
          <p className="eyebrow">{admin ? "Work" : "Your applications"}</p>
          <h1 className="h2 mb-1">{user?.instance.name}</h1>
          <p className="text-secondary mb-0">
            {admin
              ? "Open installed applications for day-to-day work. Install and people stay in Admin Workspace. Tables stay in Studio."
              : "Applications your admin has installed."}
          </p>
        </div>
        {admin ? (
          <div className="d-flex flex-wrap gap-2">
            <Link className="btn btn-outline-secondary" to="/admin">Admin Workspace</Link>
            <Link className="btn btn-outline-secondary" to="/studio">Developer Studio</Link>
          </div>
        ) : null}
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {apps && apps.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">Nothing is installed yet</h2>
          <p className="mb-0 text-secondary">
            {admin ? "Install an application from Admin Workspace." : "Your admin has not installed an application for this instance."}
          </p>
        </section>
      ) : null}
      {apps && apps.length > 0 ? (
        <ul className="app-grid">
          {apps.map((app) => (
            <li key={app.code} className="app-card">
              <div>
                <h2 className="h5 mb-1">{app.name}</h2>
                <p className="text-secondary mb-0">{app.description}</p>
              </div>
              <div className="app-card-actions">
                {app.installed && app.licensed && app.code === "HRSD" ? (
                  <Link className="btn btn-accent" to="/apps/hrsd">
                    Open
                  </Link>
                ) : null}
                {app.installed && app.licensed && app.code !== "HRSD" ? <span className="status-pill">Installed</span> : null}
                {app.installed && !app.licensed ? <span className="status-pill">Turned off</span> : null}
                {!app.installed ? <span className="status-pill">Not installed</span> : null}
              </div>
            </li>
          ))}
        </ul>
      ) : null}
    </AppShell>
  );
}
