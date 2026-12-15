import { useEffect, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import { fetchApplications, fetchUpgradeHistory, installApplication, upgradeApplication } from "../api";
import type { InstallableApp, UpgradeEvent } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function AdminHomePage() {
  const { user } = useAuth();
  const [apps, setApps] = useState<InstallableApp[] | null>(null);
  const [upgrades, setUpgrades] = useState<UpgradeEvent[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [installing, setInstalling] = useState<string | null>(null);
  const [upgrading, setUpgrading] = useState<string | null>(null);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchApplications(), fetchUpgradeHistory()])
      .then(([listed, history]) => {
        setApps(listed);
        setUpgrades(history);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load applications"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function install(code: string) {
    setError(null);
    setInstalling(code);
    try {
      const installed = await installApplication(code);
      setApps((current) => current?.map((app) => (app.code === installed.code ? installed : app)) ?? [installed]);
      setUpgrades(await fetchUpgradeHistory());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to install the application");
    } finally {
      setInstalling(null);
    }
  }

  async function upgrade(code: string) {
    setError(null);
    setUpgrading(code);
    try {
      const upgraded = await upgradeApplication(code);
      setApps((current) => current?.map((app) => (app.code === upgraded.code ? upgraded : app)) ?? [upgraded]);
      setUpgrades(await fetchUpgradeHistory());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to upgrade the application");
    } finally {
      setUpgrading(null);
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2 mb-1">Administration</h1>
          <p className="text-secondary mb-0">People, groups, install, and instance settings for {user?.instance.name}. Building tables stays in Studio. Upgrades follow this instance&apos;s release track.</p>
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="panel mb-3">
        <h2 className="h5">Shortcuts</h2>
        <div className="d-flex flex-wrap gap-2">
          <Link className="btn btn-outline-secondary btn-sm" to="/people">Users</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/groups">Groups</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/branding">Branding</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/properties">System properties</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/sign-on">Single sign-on</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/jobs">Scheduled jobs</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/integration">Outbound integration</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/api-keys">API keys</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/reports">Reports</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/portal">Portal designer</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin/journeys">Journey designer</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/studio">Open Studio</Link>
        </div>
      </section>
      <div className="list-banner hr-banner mb-3">
        <div>
          <p className="eyebrow">Subscription</p>
          <h2 className="h5 mb-0">Install applications</h2>
        </div>
        <p className="hr-banner-note">Install an application for the people in this instance. Day-to-day work stays under Work.</p>
      </div>
      {apps && apps.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">Nothing is available yet</h2>
          <p className="mb-0 text-secondary">No applications are listed for this instance.</p>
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
                {app.installed && app.licensed && app.latestVersion > app.version ? (
                  <button className="btn btn-accent" type="button" disabled={upgrading === app.code} onClick={() => void upgrade(app.code)}>
                    {upgrading === app.code ? "Upgrading…" : "Upgrade"}
                  </button>
                ) : null}
                {app.installed && app.licensed && app.latestVersion <= app.version ? <span className="status-pill">Installed</span> : null}
                {app.installed && !app.licensed ? <span className="status-pill">Turned off</span> : null}
                {!app.installed && app.licensed && app.installable ? (
                  <button className="btn btn-accent" type="button" disabled={installing === app.code} onClick={() => void install(app.code)}>
                    {installing === app.code ? "Installing…" : "Install"}
                  </button>
                ) : null}
                {!app.installed && app.licensed && !app.installable ? <span className="status-pill">In the subscription</span> : null}
                {!app.installed && !app.licensed ? <span className="status-pill">Not in the subscription</span> : null}
              </div>
            </li>
          ))}
        </ul>
      ) : null}
      <section className="panel mt-3">
        <h2 className="h5">Upgrade history</h2>
        {upgrades.length === 0 ? (
          <p className="text-secondary mb-0">Installs and upgrades for this instance appear here.</p>
        ) : (
          <ul className="mb-0">
            {upgrades.map((event) => (
              <li key={event.id}>
                {event.applicationCode} {event.fromVersion} → {event.toVersion} ({event.releaseTrack}) · {new Date(event.createdAt).toLocaleString()}
              </li>
            ))}
          </ul>
        )}
      </section>
    </AppShell>
  );
}
