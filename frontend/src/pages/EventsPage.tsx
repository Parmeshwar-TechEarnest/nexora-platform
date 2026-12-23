import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  createScriptAction,
  enqueuePlatformEvent,
  fetchEventQueue,
  fetchEventRegistry,
  fetchScriptActions,
  processEventQueue,
  registerPlatformEvent,
} from "../api";
import type { EventQueueRecord, EventRegistryRecord, ScriptActionRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function EventsPage() {
  const { user } = useAuth();
  const [registry, setRegistry] = useState<EventRegistryRecord[]>([]);
  const [actions, setActions] = useState<ScriptActionRecord[]>([]);
  const [queue, setQueue] = useState<EventQueueRecord[]>([]);

  const [eventName, setEventName] = useState("incident.escalated");
  const [tableName, setTableName] = useState("Incident");
  const [eventDesc, setEventDesc] = useState("");

  const [actionName, setActionName] = useState("");
  const [actionEvent, setActionEvent] = useState("incident.escalated");
  const [actionScript, setActionScript] = useState('gs.info("Handled event!");');

  const [queueEvent, setQueueEvent] = useState("incident.escalated");
  const [parm1, setParm1] = useState("");
  const [processMsg, setProcessMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [r, a, q] = await Promise.all([fetchEventRegistry(), fetchScriptActions(), fetchEventQueue()]);
    setRegistry(r);
    setActions(a);
    setQueue(q);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") return;
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load events"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function runAction(fn: () => Promise<unknown>) {
    setBusy(true);
    setError(null);
    try {
      await fn();
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Action failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {processMsg ? <div className="alert alert-info">{processMsg}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Event Registry &amp; Queue</h1>
        <p className="text-secondary small mb-0">Register platform events, bind Script Actions, queue events, and process them asynchronously.</p>
      </div>

      <div className="studio-grid mb-3">
        <section className="panel">
          <h2 className="h5">1. Event Registry</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Event name" value={eventName} onChange={(e) => setEventName(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Table" value={tableName} onChange={(e) => setTableName(e.target.value)} />
            </div>
          </div>
          <input className="form-control form-control-sm mb-2" placeholder="Description" value={eventDesc} onChange={(e) => setEventDesc(e.target.value)} />
          <button
            type="button"
            className="btn btn-accent btn-sm mb-3"
            disabled={busy || !eventName.trim()}
            onClick={() => void runAction(async () => {
              await registerPlatformEvent({ eventName, tableName, description: eventDesc });
              setEventDesc("");
            })}
          >
            Register Event
          </button>
          <div className="list-group">
            {registry.map((e) => (
              <div key={e.id} className="list-group-item small">
                <code>{e.eventName}</code> {e.tableName ? `(${e.tableName})` : ""}
              </div>
            ))}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">2. Script Actions</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Action name" value={actionName} onChange={(e) => setActionName(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Event name" value={actionEvent} onChange={(e) => setActionEvent(e.target.value)} />
            </div>
          </div>
          <textarea className="form-control font-monospace small mb-2" rows={3} value={actionScript} onChange={(e) => setActionScript(e.target.value)} />
          <button
            type="button"
            className="btn btn-outline-primary btn-sm mb-3"
            disabled={busy || !actionName.trim() || !actionEvent.trim()}
            onClick={() => void runAction(async () => {
              await createScriptAction({ name: actionName, eventName: actionEvent, script: actionScript });
              setActionName("");
            })}
          >
            Save Script Action
          </button>
          <div className="list-group">
            {actions.map((a) => (
              <div key={a.id} className="list-group-item small">
                <strong>{a.name}</strong> → <code>{a.eventName}</code>
              </div>
            ))}
          </div>
        </section>
      </div>

      <section className="panel">
        <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
          <h2 className="h5 mb-0">3. Event Queue</h2>
          <button
            type="button"
            className="btn btn-accent btn-sm"
            disabled={busy}
            onClick={() => void runAction(async () => {
              const res = await processEventQueue();
              setProcessMsg(`Processed: ${res.processed}, Failed: ${res.failed}`);
            })}
          >
            Process Queue
          </button>
        </div>
        <div className="row g-2 mb-3">
          <div className="col-md-5">
            <input className="form-control form-control-sm" placeholder="Event name" value={queueEvent} onChange={(e) => setQueueEvent(e.target.value)} />
          </div>
          <div className="col-md-5">
            <input className="form-control form-control-sm" placeholder="Parameter 1" value={parm1} onChange={(e) => setParm1(e.target.value)} />
          </div>
          <div className="col-md-2">
            <button
              type="button"
              className="btn btn-outline-primary btn-sm w-100"
              disabled={busy || !queueEvent.trim()}
              onClick={() => void runAction(async () => {
                await enqueuePlatformEvent({ eventName: queueEvent, parm1 });
                setParm1("");
              })}
            >
              Queue Event
            </button>
          </div>
        </div>
        <div className="list-group">
          {queue.slice(0, 15).map((q) => (
            <div key={q.id} className="list-group-item small">
              <code>{q.eventName}</code> · <span className="badge text-bg-light">{q.state}</span>
              {q.parm1 ? ` · parm1: ${q.parm1}` : ""}
              {q.errorMessage ? <span className="text-danger ms-2">{q.errorMessage}</span> : null}
            </div>
          ))}
        </div>
      </section>
    </AppShell>
  );
}
