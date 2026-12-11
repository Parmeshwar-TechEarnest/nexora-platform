import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import {
  createOutboundEndpoint,
  deleteOutboundEndpoint,
  fetchOutboundAddress,
  fetchOutboundCalls,
  fetchOutboundEndpoints,
  saveOutboundAddress,
} from "../api";
import type { OutboundCall, OutboundEndpoint } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const empty = { name: "", address: "" };

export function IntegrationPage() {
  const { user } = useAuth();
  const [primary, setPrimary] = useState("");
  const [endpoints, setEndpoints] = useState<OutboundEndpoint[]>([]);
  const [calls, setCalls] = useState<OutboundCall[]>([]);
  const [draft, setDraft] = useState(empty);
  const [error, setError] = useState<string | null>(null);
  const [savingPrimary, setSavingPrimary] = useState(false);
  const [savingEndpoint, setSavingEndpoint] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchOutboundAddress(), fetchOutboundEndpoints(), fetchOutboundCalls()])
      .then(([address, listed, recent]) => {
        setPrimary(address.address);
        setEndpoints(listed);
        setCalls(recent);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load outbound settings"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onSavePrimary(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingPrimary(true);
    setError(null);
    try {
      const saved = await saveOutboundAddress(primary.trim());
      setPrimary(saved.address);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the primary address");
    } finally {
      setSavingPrimary(false);
    }
  }

  async function onAddEndpoint(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingEndpoint(true);
    setError(null);
    try {
      const saved = await createOutboundEndpoint({
        name: draft.name.trim(),
        address: draft.address.trim(),
      });
      setEndpoints((current) => [...current, saved].sort((left, right) => left.name.localeCompare(right.name)));
      setDraft(empty);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to add the endpoint");
    } finally {
      setSavingEndpoint(false);
    }
  }

  async function onRemove(endpoint: OutboundEndpoint) {
    setError(null);
    try {
      await deleteOutboundEndpoint(endpoint.id);
      setEndpoints((current) => current.filter((item) => item.id !== endpoint.id));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to remove the endpoint");
    }
  }

  async function refreshCalls() {
    setError(null);
    try {
      setCalls(await fetchOutboundCalls());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to load call results");
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>Outbound integration</h1>
        </div>
        <p className="hr-banner-note">After a record is saved, each address receives the change. A failed call stays on this page and does not undo the save.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <form className="panel" onSubmit={(event) => void onSavePrimary(event)}>
        <h2 className="h5">Primary address</h2>
        <p className="text-muted small">Stored as integration.address. Leave blank to skip the primary call.</p>
        <label className="form-label" htmlFor="primary-address">Address</label>
        <input
          id="primary-address"
          className="form-control"
          placeholder="https://hooks.example.com/desk"
          value={primary}
          onChange={(event) => setPrimary(event.target.value)}
        />
        <button className="btn btn-accent mt-3" type="submit" disabled={savingPrimary}>{savingPrimary ? "Saving…" : "Save primary address"}</button>
      </form>
      <section className="panel">
        <h2 className="h5">Additional addresses</h2>
        <ul className="hr-cases">
          {endpoints.map((endpoint) => (
            <li key={endpoint.id}>
              <div className="op-instance">
                <div>
                  <strong>{endpoint.name}</strong>
                  <span className="hr-case-for">{endpoint.address}</span>
                </div>
                <button className="btn btn-sm btn-outline-danger" type="button" onClick={() => void onRemove(endpoint)}>Remove</button>
              </div>
            </li>
          ))}
          {endpoints.length === 0 ? <li className="text-muted">No additional addresses yet.</li> : null}
        </ul>
        <form className="row g-2 align-items-end mt-2" onSubmit={(event) => void onAddEndpoint(event)}>
          <div className="col-md-4">
            <label className="form-label" htmlFor="endpoint-name">Name</label>
            <input id="endpoint-name" className="form-control form-control-sm" value={draft.name} onChange={(event) => setDraft({ ...draft, name: event.target.value })} />
          </div>
          <div className="col-md-6">
            <label className="form-label" htmlFor="endpoint-address">Address</label>
            <input id="endpoint-address" className="form-control form-control-sm" value={draft.address} onChange={(event) => setDraft({ ...draft, address: event.target.value })} />
          </div>
          <div className="col-md-2">
            <button className="btn btn-accent btn-sm w-100" type="submit" disabled={savingEndpoint}>{savingEndpoint ? "Adding…" : "Add"}</button>
          </div>
        </form>
      </section>
      <section className="panel">
        <div className="d-flex justify-content-between align-items-center mb-2">
          <h2 className="h5 mb-0">Recent calls</h2>
          <button className="btn btn-sm btn-outline-secondary" type="button" onClick={() => void refreshCalls()}>Refresh</button>
        </div>
        <ul className="hr-cases">
          {calls.map((call) => (
            <li key={call.id}>
              <div className="op-instance">
                <div>
                  <strong>{call.endpointName}</strong>
                  <span className="hr-case-for">
                    {call.tableLabel} {call.recordNumber} · {call.succeeded ? "Succeeded" : "Failed"}
                    {call.statusCode != null ? ` · HTTP ${call.statusCode}` : ""}
                    {call.detail ? ` · ${call.detail}` : ""}
                  </span>
                  <span className="hr-case-for">{new Date(call.calledAt).toLocaleString()}</span>
                </div>
                <span className={call.succeeded ? "badge text-bg-success" : "badge text-bg-danger"}>{call.succeeded ? "OK" : "Failed"}</span>
              </div>
            </li>
          ))}
          {calls.length === 0 ? <li className="text-muted">No outbound calls yet.</li> : null}
        </ul>
      </section>
    </AppShell>
  );
}
