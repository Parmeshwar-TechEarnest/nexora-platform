import { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchHrisAdapters, fetchOpenHrisConflicts, fetchRecords, fetchTables, resolveHrisConflict } from "../api";
import type { HrisAdapterInfo, HrisConflict, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function HrisPage() {
  const { user } = useAuth();
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [conflicts, setConflicts] = useState<HrisConflict[]>([]);
  const [adapters, setAdapters] = useState<HrisAdapterInfo[]>([]);
  const [connectors, setConnectors] = useState<Array<{
    id: string;
    name: string;
    provider: string;
    status: string;
    tenant: string;
    authReady: boolean;
  }>>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const conflictTable = useMemo(
    () => tables.find((table) => table.label === "HRIS sync conflict" && table.applicationName === "HRIS connectors"),
    [tables],
  );
  const connectorTable = useMemo(
    () => tables.find((table) => table.label === "HRIS connector" && table.applicationName === "HRIS connectors"),
    [tables],
  );

  const reload = useCallback(() => {
    if (!connectorTable) {
      return;
    }
    Promise.all([fetchOpenHrisConflicts(), fetchRecords(connectorTable.id), fetchHrisAdapters()])
      .then(([open, connectorRows, listedAdapters]) => {
        setConflicts(open);
        setAdapters(listedAdapters);
        setConnectors(connectorRows.map((row) => {
          const provider = row.values.provider ?? "";
          const needsAuth = provider !== "" && provider !== "Stub";
          const authReady = !needsAuth
            || Boolean(row.values.client_id?.trim() && row.values.client_secret?.trim() && row.values.tenant?.trim());
          return {
            id: row.id,
            name: row.values.name ?? "",
            provider,
            status: row.values.status ?? "",
            tenant: row.values.tenant ?? "",
            authReady,
          };
        }));
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load HRIS conflicts"));
  }, [connectorTable]);

  useEffect(() => {
    fetchTables()
      .then(setTables)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load tables"));
  }, []);

  useEffect(() => {
    reload();
  }, [reload]);

  const staff = Boolean(user && (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT")));

  function onResolve(conflict: HrisConflict, decision: "KEEP_LOCAL" | "TAKE_INBOUND") {
    setSubmitting(true);
    setError(null);
    setNotice(null);
    resolveHrisConflict(conflict.id, decision)
      .then((result) => {
        setNotice(`${result.decision.replace("_", " ")} · ${result.detail}`);
        reload();
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to resolve conflict"))
      .finally(() => setSubmitting(false));
  }

  return (
    <AppShell>
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">HRIS</p>
          <h1>HRIS connectors</h1>
        </div>
        <p className="hr-banner-note">
          Named adapters (Workday, SAP, SuccessFactors) need Client id, Client secret, and Tenant. Resolve Open conflicts here.
        </p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {notice ? <div className="alert alert-success">{notice}</div> : null}
      {!conflictTable || !connectorTable ? (
        <section className="empty-panel">
          <h2 className="h5">HRIS not installed</h2>
          <p className="mb-0 text-secondary">
            Enable <strong>HRIS</strong> in Instance Manager and install <strong>HRIS connectors</strong> from Admin.
          </p>
        </section>
      ) : (
        <>
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Adapters <span className="sn-count">{adapters.length}</span></h2>
            </div>
            {adapters.length === 0 ? (
              <p className="text-secondary mb-0">No adapters loaded.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {adapters.map((adapter) => (
                  <li key={adapter.code}>
                    <span className="hr-case-number">{adapter.code}</span>
                    <strong>{adapter.authFields.length === 0 ? "No vendor auth" : `Auth: ${adapter.authFields.join(", ")}`}</strong>
                    <span className="hr-case-for">
                      Sample keys: {Object.keys(adapter.samplePayload).join(", ") || "—"}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Connectors <span className="sn-count">{connectors.length}</span></h2>
              <Link className="btn btn-sm btn-outline-secondary" to={`/tables/${connectorTable.id}`}>Open list</Link>
            </div>
            {connectors.length === 0 ? (
              <p className="text-secondary mb-0">No connectors yet.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {connectors.map((row) => (
                  <li key={row.id}>
                    <Link to={`/tables/${connectorTable.id}?open=${row.id}`}>
                      <span className="hr-case-number">{row.provider || "—"}</span>
                      <strong>{row.name}</strong>
                    </Link>
                    <span className="hr-case-for">
                      {row.status}
                      {row.tenant ? ` · ${row.tenant}` : ""}
                      {" · "}
                      {row.authReady ? "Auth ready" : "Auth needed"}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Open conflicts <span className="sn-count">{conflicts.length}</span></h2>
              <Link className="btn btn-sm btn-outline-secondary" to={`/tables/${conflictTable.id}`}>All conflicts</Link>
            </div>
            {!staff ? (
              <p className="text-secondary mb-0">Only HR staff can resolve conflicts.</p>
            ) : conflicts.length === 0 ? (
              <p className="text-secondary mb-0">No open conflicts.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {conflicts.map((conflict) => (
                  <li key={conflict.id}>
                    <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                      <div>
                        <Link to={`/tables/${conflictTable.id}?open=${conflict.id}`}>
                          <span className="hr-case-number">{conflict.externalId || conflict.id.slice(0, 8)}</span>
                          <strong>{conflict.field}</strong>
                        </Link>
                        <span className="hr-case-for">{conflict.shortDescription || "Conflict"}</span>
                        <p className="text-secondary small mb-0 mt-1">
                          Local: <code>{conflict.currentValue || "—"}</code>
                          {" · "}
                          Inbound: <code>{conflict.incomingValue || "—"}</code>
                        </p>
                      </div>
                      <div className="d-flex flex-wrap gap-2">
                        <button
                          type="button"
                          className="btn btn-sm btn-outline-secondary"
                          disabled={submitting}
                          onClick={() => onResolve(conflict, "KEEP_LOCAL")}
                        >
                          Keep local
                        </button>
                        <button
                          type="button"
                          className="btn btn-sm btn-accent"
                          disabled={submitting}
                          onClick={() => onResolve(conflict, "TAKE_INBOUND")}
                        >
                          Take inbound
                        </button>
                      </div>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </AppShell>
  );
}
