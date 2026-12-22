import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchApplications, fetchDashboards, fetchDashboardWidgetData, fetchWorkspaceHome } from "../api";
import type { DashboardSummary, DashboardWidgetData, InstallableApp, WorkspaceHome, WorkspaceHomeItem } from "../api";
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

function recordPath(item: WorkspaceHomeItem): string {
  return `/tables/${item.tableId}?open=${item.recordId}`;
}

function RecordList({ items, empty }: { items: WorkspaceHomeItem[]; empty: string }) {
  if (items.length === 0) {
    return <p className="home-empty-inline">{empty}</p>;
  }
  return (
    <ul className="home-work-list">
      {items.map((item) => (
        <li key={`${item.tableId}-${item.recordId}`}>
          <Link to={recordPath(item)}>
            <strong>{item.number}</strong>
            <span>{item.shortDescription}</span>
            <em>{item.tableLabel}{item.state ? ` · ${item.state}` : ""}</em>
          </Link>
        </li>
      ))}
    </ul>
  );
}

export function HomePage() {
  const { user } = useAuth();
  const [apps, setApps] = useState<InstallableApp[] | null>(null);
  const [home, setHome] = useState<WorkspaceHome | null>(null);
  const [dashboards, setDashboards] = useState<DashboardSummary[]>([]);
  const [selectedDashId, setSelectedDashId] = useState("");
  const [widgetData, setWidgetData] = useState<Record<string, DashboardWidgetData>>({});
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!user) {
      return;
    }
    Promise.all([fetchApplications(), fetchWorkspaceHome(), fetchDashboards()])
      .then(([listed, workspace, loadedDashboards]) => {
        setApps(listed);
        setHome(workspace);
        setDashboards(loadedDashboards);
        if (loadedDashboards.length > 0) {
          setSelectedDashId(loadedDashboards[0].id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load workspace home"));
  }, [user]);

  useEffect(() => {
    const dash = dashboards.find((entry) => entry.id === selectedDashId);
    if (!dash) {
      return;
    }
    let cancelled = false;
    Promise.all(
      dash.widgets.map((widget) =>
        fetchDashboardWidgetData(dash.id, widget.id).then((data) => [widget.id, data] as const),
      ),
    )
      .then((entries) => {
        if (!cancelled) {
          setWidgetData(Object.fromEntries(entries));
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [dashboards, selectedDashId]);

  const activeDashboard = dashboards.find((entry) => entry.id === selectedDashId) ?? null;

  const admin = user?.role === "ADMIN";
  const agent = home?.persona === "agent";
  const firstName = (user?.displayName ?? "").trim().split(/\s+/)[0] || "there";

  const shortcuts = useMemo<Shortcut[]>(() => {
    if (agent) {
      return [
        { label: "Inbox", detail: "Approvals and notifications", to: "/inbox" },
        { label: "Service Catalog", detail: "Browse and submit catalog items", to: "/catalog" },
        { label: "Employee Center", detail: "Self-service portal", to: "/portal" },
      ];
    }
    return [
      { label: "Employee Center", detail: "Requests, topics, and self-service", to: "/portal" },
      { label: "Service Catalog", detail: "Browse and submit catalog items", to: "/catalog" },
      { label: "Inbox", detail: "Approvals and notifications", to: "/inbox" },
    ];
  }, [agent]);

  const readyApps = useMemo(
    () => (apps ?? []).filter((app) => app.installed && app.licensed),
    [apps],
  );

  return (
    <AppShell workspace="work">
      <div className="home-page" data-home-persona={home?.persona ?? "loading"}>
        <header className="home-hero">
          <div>
            <p className="eyebrow">Work</p>
            <h1>Good day, {firstName}</h1>
            <p className="text-secondary mb-0">
              {user?.instance.name}
              {agent
                ? " · your queue, my work, and approvals."
                : " · your requests, approvals, and self-service."}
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
        {!home && !error ? <p className="page-status">Loading your workspace…</p> : null}

        {home ? (
          <>
            <section className="home-section" aria-labelledby="home-summary">
              <div className="home-section-head">
                <h2 id="home-summary">{agent ? "Agent summary" : "My summary"}</h2>
                <p>{agent ? "Open work assigned to you and items waiting in the queue." : "Requests you opened and items waiting on you."}</p>
              </div>
              <ul className="home-stat-grid">
                {agent ? (
                  <>
                    <li className="home-stat" data-home-stat="my-work">
                      <strong>{home.myWorkCount}</strong>
                      <span>My work</span>
                    </li>
                    <li className="home-stat" data-home-stat="unassigned">
                      <strong>{home.unassignedCount}</strong>
                      <span>Unassigned</span>
                    </li>
                  </>
                ) : (
                  <li className="home-stat" data-home-stat="my-requests">
                    <strong>{home.myRequestsCount}</strong>
                    <span>My requests</span>
                  </li>
                )}
                <li className="home-stat" data-home-stat="approvals">
                  <strong>{home.pendingApprovalCount}</strong>
                  <span>Approvals</span>
                </li>
                <li className="home-stat" data-home-stat="notifications">
                  <strong>{home.notificationCount}</strong>
                  <span>Notifications</span>
                </li>
              </ul>
            </section>

            <div className="home-columns">
              {agent ? (
                <>
                  <section className="home-panel" aria-labelledby="home-my-work">
                    <div className="home-panel-head">
                      <h2 id="home-my-work">My work</h2>
                      <span>{home.myWorkCount}</span>
                    </div>
                    <RecordList items={home.myWork} empty="Nothing is assigned to you." />
                  </section>
                  <section className="home-panel" aria-labelledby="home-unassigned">
                    <div className="home-panel-head">
                      <h2 id="home-unassigned">Unassigned queue</h2>
                      <span>{home.unassignedCount}</span>
                    </div>
                    <RecordList items={home.unassigned} empty="No unassigned open tasks." />
                  </section>
                </>
              ) : (
                <section className="home-panel" aria-labelledby="home-my-requests">
                  <div className="home-panel-head">
                    <h2 id="home-my-requests">My requests</h2>
                    <span>{home.myRequestsCount}</span>
                  </div>
                  <RecordList items={home.myRequests} empty="You have not opened any requests yet." />
                </section>
              )}

              <section className="home-panel" aria-labelledby="home-approvals">
                <div className="home-panel-head">
                  <h2 id="home-approvals">Approvals</h2>
                  <Link to="/inbox">Inbox</Link>
                </div>
                {home.pendingApprovals.length === 0 ? (
                  <p className="home-empty-inline">No approvals waiting for you.</p>
                ) : (
                  <ul className="home-work-list">
                    {home.pendingApprovals.map((item) => (
                      <li key={item.id}>
                        <Link to="/inbox">
                          <strong>{item.flowName}</strong>
                          <span>Asked {new Date(item.askedAt).toLocaleString()}</span>
                          <em>Pending</em>
                        </Link>
                      </li>
                    ))}
                  </ul>
                )}
              </section>

              <section className="home-panel" aria-labelledby="home-notices">
                <div className="home-panel-head">
                  <h2 id="home-notices">Recent notifications</h2>
                  <Link to="/inbox">Inbox</Link>
                </div>
                {home.recentNotifications.length === 0 ? (
                  <p className="home-empty-inline">No notifications yet.</p>
                ) : (
                  <ul className="home-work-list">
                    {home.recentNotifications.map((item) => (
                      <li key={item.id}>
                        <Link to="/inbox">
                          <strong>{item.subject}</strong>
                          <span>{item.body}</span>
                          <em>{new Date(item.createdAt).toLocaleString()}</em>
                        </Link>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            </div>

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

            {readyApps.length > 0 ? (
              <section className="home-section" aria-labelledby="home-apps">
                <div className="home-section-head">
                  <h2 id="home-apps">Installed applications</h2>
                  <p>Open an installed product for this instance.</p>
                </div>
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
              </section>
            ) : null}
          </>
        ) : null}
      </div>
      {activeDashboard ? (
        <section className="panel mt-3" data-home-dashboard="true">
          <div className="d-flex justify-content-between align-items-center mb-3">
            <h2 className="h5 mb-0">{activeDashboard.name}</h2>
            <div className="d-flex align-items-center gap-2">
              {dashboards.length > 1 ? (
                <select
                  className="form-select form-select-sm"
                  value={selectedDashId}
                  onChange={(e) => setSelectedDashId(e.target.value)}
                >
                  {dashboards.map((d) => (
                    <option key={d.id} value={d.id}>{d.name}</option>
                  ))}
                </select>
              ) : null}
              <Link className="btn btn-outline-secondary btn-sm" to="/dashboards">Open Dashboards</Link>
            </div>
          </div>
          <div className="row g-3">
            {activeDashboard.widgets.map((widget) => {
              const data = widgetData[widget.id];
              return (
                <div className="col-md-4" key={widget.id}>
                  <div className="border rounded p-3 h-100">
                    <div className="d-flex justify-content-between align-items-center mb-2">
                      <strong>{widget.title}</strong>
                      <span className="badge text-bg-light">{widget.widgetType}</span>
                    </div>
                    {!data ? (
                      <p className="text-secondary small mb-0">Loading...</p>
                    ) : widget.widgetType === "COUNT" ? (
                      <div className="display-6 fw-semibold">{data.count}</div>
                    ) : widget.widgetType === "CHART" ? (
                      <div className="d-flex flex-column gap-1">
                        {data.buckets.map((bucket) => (
                          <div key={bucket.label} className="d-flex justify-content-between small">
                            <span>{bucket.label}</span>
                            <span className="fw-semibold">{bucket.count}</span>
                          </div>
                        ))}
                      </div>
                    ) : (
                      <div className="small text-secondary">{data.count} records</div>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        </section>
      ) : null}
    </AppShell>
  );
}
