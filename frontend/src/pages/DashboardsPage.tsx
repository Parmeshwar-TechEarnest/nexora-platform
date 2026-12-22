import { useEffect, useMemo, useState } from "react";
import {
  addDashboardWidget,
  createDashboard,
  deleteDashboardWidget,
  fetchDashboards,
  fetchDashboardWidgetData,
  fetchTables,
} from "../api";
import type { DashboardSummary, DashboardWidgetData, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function DashboardsPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const [dashboards, setDashboards] = useState<DashboardSummary[]>([]);
  const [selectedId, setSelectedId] = useState("");
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [widgetData, setWidgetData] = useState<Record<string, DashboardWidgetData>>({});
  const [newName, setNewName] = useState("");
  const [newDescription, setNewDescription] = useState("");
  const [widgetTitle, setWidgetTitle] = useState("");
  const [widgetType, setWidgetType] = useState<"COUNT" | "LIST" | "CHART">("COUNT");
  const [widgetTableId, setWidgetTableId] = useState("");
  const [widgetGroupBy, setWidgetGroupBy] = useState("state");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const selected = useMemo(
    () => dashboards.find((entry) => entry.id === selectedId) ?? null,
    [dashboards, selectedId],
  );

  async function reload(keepId?: string) {
    const [loadedDashboards, loadedTables] = await Promise.all([fetchDashboards(), fetchTables()]);
    setDashboards(loadedDashboards);
    setTables(loadedTables);
    if (!widgetTableId && loadedTables.length > 0) {
      setWidgetTableId(loadedTables[0].id);
    }
    const targetId = keepId || (selectedId && loadedDashboards.some((d) => d.id === selectedId)
      ? selectedId
      : loadedDashboards[0]?.id ?? "");
    setSelectedId(targetId);
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load dashboards"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!selected) {
      return;
    }
    let cancelled = false;
    Promise.all(
      selected.widgets.map((widget) =>
        fetchDashboardWidgetData(selected.id, widget.id).then((data) => [widget.id, data] as const),
      ),
    )
      .then((entries) => {
        if (!cancelled) {
          setWidgetData(Object.fromEntries(entries));
        }
      })
      .catch((caught: unknown) => {
        if (!cancelled) {
          setError(caught instanceof Error ? caught.message : "Unable to load widget data");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selected]);

  async function handleCreateDashboard() {
    if (!newName.trim()) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const created = await createDashboard({ name: newName.trim(), description: newDescription.trim() });
      setNewName("");
      setNewDescription("");
      await reload(created.id);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create dashboard");
    } finally {
      setBusy(false);
    }
  }

  async function handleAddWidget() {
    if (!selected || !widgetTitle.trim() || !widgetTableId) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await addDashboardWidget(selected.id, {
        title: widgetTitle.trim(),
        widgetType,
        tableId: widgetTableId,
        groupByField: widgetType === "CHART" ? widgetGroupBy.trim() : "",
      });
      setWidgetTitle("");
      await reload(selected.id);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to add widget");
    } finally {
      setBusy(false);
    }
  }

  async function handleDeleteWidget(widgetId: string) {
    if (!selected) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await deleteDashboardWidget(selected.id, widgetId);
      await reload(selected.id);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to remove widget");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="studio-grid">
        <section className="panel">
          <h1 className="h5">Dashboards</h1>
          <div className="list-group mb-3">
            {dashboards.map((dash) => (
              <button
                key={dash.id}
                type="button"
                className={`list-group-item list-group-item-action ${dash.id === selectedId ? "active" : ""}`}
                onClick={() => setSelectedId(dash.id)}
              >
                <div className="fw-semibold">{dash.name}</div>
                <small>{dash.widgets.length} widgets</small>
              </button>
            ))}
            {dashboards.length === 0 ? (
              <div className="text-secondary small">No dashboards yet.</div>
            ) : null}
          </div>

          {isAdmin ? (
            <div className="border rounded p-3">
              <h2 className="h6">New dashboard</h2>
              <div className="mb-2">
                <label className="form-label" htmlFor="dash-name">Name</label>
                <input
                  id="dash-name"
                  className="form-control form-control-sm"
                  value={newName}
                  onChange={(e) => setNewName(e.target.value)}
                  placeholder="e.g. IT Queue"
                />
              </div>
              <div className="mb-2">
                <label className="form-label" htmlFor="dash-desc">Description</label>
                <input
                  id="dash-desc"
                  className="form-control form-control-sm"
                  value={newDescription}
                  onChange={(e) => setNewDescription(e.target.value)}
                />
              </div>
              <button
                type="button"
                className="btn btn-accent btn-sm"
                disabled={busy || !newName.trim()}
                onClick={() => void handleCreateDashboard()}
              >
                Create dashboard
              </button>
            </div>
          ) : null}
        </section>

        <section className="panel">
          {selected ? (
            <>
              <div className="d-flex justify-content-between align-items-start mb-3">
                <div>
                  <h2 className="h5 mb-1">{selected.name}</h2>
                  {selected.description ? <p className="text-secondary small mb-0">{selected.description}</p> : null}
                </div>
                <a
                  className="btn btn-outline-secondary btn-sm"
                  href={`/api/dashboards/${selected.id}/export.csv`}
                  download={`${selected.name}.csv`}
                >
                  Export CSV
                </a>
              </div>

              <div className="row g-3 mb-4">
                {selected.widgets.map((widget) => {
                  const data = widgetData[widget.id];
                  return (
                    <div className="col-md-6" key={widget.id}>
                      <div className="border rounded p-3 h-100">
                        <div className="d-flex justify-content-between align-items-center mb-2">
                          <strong>{widget.title}</strong>
                          <div className="d-flex align-items-center gap-2">
                            <span className="badge text-bg-light">{widget.widgetType}</span>
                            {isAdmin ? (
                              <button
                                type="button"
                                className="btn btn-outline-danger btn-sm"
                                onClick={() => void handleDeleteWidget(widget.id)}
                              >
                                Remove
                              </button>
                            ) : null}
                          </div>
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
                            {data.buckets.length === 0 ? <p className="text-secondary small mb-0">No data</p> : null}
                          </div>
                        ) : (
                          <div className="table-responsive">
                            <table className="table table-sm mb-0">
                              <thead>
                                <tr>
                                  <th>Number</th>
                                  <th>Summary</th>
                                </tr>
                              </thead>
                              <tbody>
                                {data.rows.slice(0, 8).map((row, idx) => (
                                  <tr key={String(row.id ?? idx)}>
                                    <td>{String(row.number ?? "")}</td>
                                    <td>{String(row.short_description ?? row.title ?? row.name ?? "")}</td>
                                  </tr>
                                ))}
                                {data.rows.length === 0 ? (
                                  <tr><td colSpan={2} className="text-secondary small">No records</td></tr>
                                ) : null}
                              </tbody>
                            </table>
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
                {selected.widgets.length === 0 ? (
                  <p className="text-secondary small">No widgets on this dashboard yet.</p>
                ) : null}
              </div>

              {isAdmin ? (
                <div className="border rounded p-3">
                  <h3 className="h6">Add widget</h3>
                  <div className="row g-2">
                    <div className="col-md-4">
                      <label className="form-label" htmlFor="widget-title">Title</label>
                      <input
                        id="widget-title"
                        className="form-control form-control-sm"
                        value={widgetTitle}
                        onChange={(e) => setWidgetTitle(e.target.value)}
                        placeholder="e.g. Open Incidents"
                      />
                    </div>
                    <div className="col-md-3">
                      <label className="form-label" htmlFor="widget-type">Type</label>
                      <select
                        id="widget-type"
                        className="form-select form-select-sm"
                        value={widgetType}
                        onChange={(e) => setWidgetType(e.target.value as "COUNT" | "LIST" | "CHART")}
                      >
                        <option value="COUNT">COUNT</option>
                        <option value="LIST">LIST</option>
                        <option value="CHART">CHART</option>
                      </select>
                    </div>
                    <div className="col-md-5">
                      <label className="form-label" htmlFor="widget-table">Table</label>
                      <select
                        id="widget-table"
                        className="form-select form-select-sm"
                        value={widgetTableId}
                        onChange={(e) => setWidgetTableId(e.target.value)}
                      >
                        {tables.map((t) => (
                          <option key={t.id} value={t.id}>{t.label}</option>
                        ))}
                      </select>
                    </div>
                    {widgetType === "CHART" ? (
                      <div className="col-md-4">
                        <label className="form-label" htmlFor="widget-group">Group by field</label>
                        <input
                          id="widget-group"
                          className="form-control form-control-sm"
                          value={widgetGroupBy}
                          onChange={(e) => setWidgetGroupBy(e.target.value)}
                        />
                      </div>
                    ) : null}
                  </div>
                  <button
                    type="button"
                    className="btn btn-outline-primary btn-sm mt-2"
                    disabled={busy || !widgetTitle.trim() || !widgetTableId}
                    onClick={() => void handleAddWidget()}
                  >
                    Add widget
                  </button>
                </div>
              ) : null}
            </>
          ) : (
            <p className="text-secondary mb-0">Select or create a dashboard.</p>
          )}
        </section>
      </div>
    </AppShell>
  );
}
