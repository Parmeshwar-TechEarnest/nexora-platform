import { useEffect, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import { fetchTables } from "../api";
import type { TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function StudioHomePage() {
  const { user } = useAuth();
  const [tables, setTables] = useState<TableSummary[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchTables()
      .then(setTables)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load tables"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  return (
    <AppShell workspace="studio">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Developer Studio</p>
          <h1 className="h2 mb-1">Build for {user?.instance.name}</h1>
          <p className="text-secondary mb-0">Tables, forms, and lists live here. People and install stay in Admin Workspace.</p>
        </div>
        <Link className="btn btn-accent" to="/tables/new">New table</Link>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="panel mb-3">
        <h2 className="h5">Dictionary</h2>
        <div className="d-flex flex-wrap gap-2">
          <Link className="btn btn-outline-secondary btn-sm" to="/tables">All tables</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/tables/new">Create New</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/studio/catalog">Service Catalog</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/studio/knowledge">Knowledge</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/studio/flows">Flow builder</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/admin">Open Admin</Link>
          <Link className="btn btn-outline-secondary btn-sm" to="/home">Open Work</Link>
        </div>
      </section>
      {tables && tables.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">No tables yet</h2>
          <p className="mb-0 text-secondary">Create a table here. The same API serves Work and Admin.</p>
        </section>
      ) : null}
      {tables && tables.length > 0 ? (
        <div className="record-table">
          <table className="table mb-0">
            <thead>
              <tr>
                <th>Label</th>
                <th>Application</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {tables.map((table) => (
                <tr key={table.id}>
                  <td><Link to={`/studio/tables/${table.id}`}>{table.label}</Link></td>
                  <td>{table.applicationName}</td>
                  <td><Link to={`/studio/tables/${table.id}`}>Configure</Link></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </AppShell>
  );
}
