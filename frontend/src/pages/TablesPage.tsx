import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { fetchTables } from "../api";
import type { TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function TablesPage() {
  const { user } = useAuth();
  const [tables, setTables] = useState<TableSummary[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchTables()
      .then(setTables)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load tables"));
  }, []);

  return (
    <AppShell workspace="studio">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Developer Studio</p>
          <h1 className="h2 mb-1">Tables</h1>
          <p className="text-secondary mb-0">Tables defined for {user?.instance.name}.</p>
        </div>
        {user?.role === "ADMIN" ? (
          <Link className="btn btn-accent" to="/tables/new">
            New table
          </Link>
        ) : null}
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {tables && tables.length === 0 ? (
        <section className="empty-panel">
          <h2 className="h5">No tables yet</h2>
          <p className="mb-0 text-secondary">An admin defines a table, and the platform creates it in the database.</p>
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
