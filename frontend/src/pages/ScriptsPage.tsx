import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  callGlideAjax,
  fetchScriptIncludes,
  fetchScriptLogs,
  runBackgroundScript,
  saveScriptInclude,
} from "../api";
import type { RunScriptResult, ScriptIncludeRecord, ScriptLogRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const DEFAULT_SCRIPT = `var gr = new GlideRecord("Incident");
gr.query();
var count = 0;
while (gr.next()) {
  count++;
}
gs.info("Total incidents: " + count);
count;`;

export function ScriptsPage() {
  const { user } = useAuth();
  const [script, setScript] = useState(DEFAULT_SCRIPT);
  const [runResult, setRunResult] = useState<RunScriptResult | null>(null);
  const [includes, setIncludes] = useState<ScriptIncludeRecord[]>([]);
  const [logs, setLogs] = useState<ScriptLogRecord[]>([]);
  const [incName, setIncName] = useState("");
  const [incApiName, setIncApiName] = useState("");
  const [incScript, setIncScript] = useState("function hello(name) { return 'Hello ' + name; }");
  const [incClientCallable, setIncClientCallable] = useState(false);
  const [clientScript, setClientScript] = useState(
    `g_form.setValue("priority", "1");\ng_form.addInfoMessage("User: " + g_user.userName + " (" + g_user.role + ")");`,
  );
  const [clientOutput, setClientOutput] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [loadedIncludes, loadedLogs] = await Promise.all([fetchScriptIncludes(), fetchScriptLogs()]);
    setIncludes(loadedIncludes);
    setLogs(loadedLogs);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load scripts"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleRun() {
    setBusy(true);
    setError(null);
    try {
      const res = await runBackgroundScript(script, "Background Script");
      setRunResult(res);
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Script execution failed");
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveInclude() {
    if (!incName.trim() || !incApiName.trim() || !incScript.trim()) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await saveScriptInclude({
        name: incName.trim(),
        apiName: incApiName.trim(),
        script: incScript,
        clientCallable: incClientCallable,
      });
      setIncName("");
      setIncApiName("");
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save Script Include");
    } finally {
      setBusy(false);
    }
  }

  function handleRunClientScript() {
    const out: string[] = [];
    const formState: Record<string, string> = {};
    const g_form = {
      getValue: (f: string) => formState[f] ?? "",
      setValue: (f: string, v: string) => { formState[f] = v; out.push(`g_form.setValue(${f}, ${v})`); },
      setMandatory: (f: string, b: boolean) => out.push(`g_form.setMandatory(${f}, ${b})`),
      setReadOnly: (f: string, b: boolean) => out.push(`g_form.setReadOnly(${f}, ${b})`),
      setVisible: (f: string, b: boolean) => out.push(`g_form.setVisible(${f}, ${b})`),
      addInfoMessage: (m: string) => out.push(`[INFO] ${m}`),
      addErrorMessage: (m: string) => out.push(`[ERROR] ${m}`),
    };
    const g_user = {
      userName: user?.username ?? "",
      userID: user?.id ?? "",
      role: user?.role ?? "",
      hasRole: (r: string) => user?.role?.toUpperCase() === r.toUpperCase(),
    };
    try {
      const fn = new Function("g_form", "g_user", "GlideAjax", clientScript);
      fn(g_form, g_user, callGlideAjax);
      setClientOutput(out.length > 0 ? out : ["Client script executed."]);
    } catch (caught) {
      setClientOutput([`[ERROR] ${caught instanceof Error ? caught.message : String(caught)}`]);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Server-Side Scripting</h1>
        <p className="text-secondary small mb-0">Run background scripts with <code>gs</code> and <code>GlideRecord</code>, manage Script Includes, and inspect execution logs.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Background Script</h2>
          <textarea
            className="form-control font-monospace small mb-2"
            rows={10}
            value={script}
            onChange={(e) => setScript(e.target.value)}
          />
          <button
            type="button"
            className="btn btn-accent btn-sm mb-3"
            disabled={busy || !script.trim()}
            onClick={() => void handleRun()}
          >
            Run script
          </button>

          {runResult ? (
            <div className="border rounded p-2 bg-light">
              <div className="small fw-semibold mb-1">
                Status: {runResult.success ? "SUCCESS" : "ERROR"}
                {runResult.result ? ` · Return: ${runResult.result}` : ""}
              </div>
              {runResult.error ? <div className="text-danger small">{runResult.error}</div> : null}
              {runResult.output.map((line, i) => (
                <div key={i} className="font-monospace small">{line}</div>
              ))}
            </div>
          ) : null}
        </section>

        <section className="panel">
          <h2 className="h5">Script Includes</h2>
          <div className="list-group mb-3">
            {includes.map((inc) => (
              <div key={inc.id} className="list-group-item">
                <div className="fw-semibold small">{inc.name} <code>{inc.apiName}</code></div>
                <div className="small text-secondary">{inc.clientCallable ? "Client-callable" : "Server-only"}</div>
              </div>
            ))}
            {includes.length === 0 ? <div className="text-secondary small">No Script Includes yet.</div> : null}
          </div>

          <h3 className="h6">New Script Include</h3>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Name" value={incName} onChange={(e) => setIncName(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="API Name" value={incApiName} onChange={(e) => setIncApiName(e.target.value)} />
            </div>
          </div>
          <textarea
            className="form-control font-monospace small mb-2"
            rows={4}
            value={incScript}
            onChange={(e) => setIncScript(e.target.value)}
          />
          <div className="form-check mb-2">
            <input
              id="inc-client"
              type="checkbox"
              className="form-check-input"
              checked={incClientCallable}
              onChange={(e) => setIncClientCallable(e.target.checked)}
            />
            <label className="form-check-label small" htmlFor="inc-client">Client-callable</label>
          </div>
          <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy || !incName.trim() || !incApiName.trim()} onClick={() => void handleSaveInclude()}>
            Save Script Include
          </button>
        </section>
      </div>

      <section className="panel mt-3">
        <h2 className="h5">Client-Side Script Tester (g_form, g_user, GlideAjax)</h2>
        <textarea
          className="form-control font-monospace small mb-2"
          rows={4}
          value={clientScript}
          onChange={(e) => setClientScript(e.target.value)}
        />
        <button type="button" className="btn btn-outline-primary btn-sm mb-2" onClick={handleRunClientScript}>
          Run Client Script
        </button>
        {clientOutput.length > 0 ? (
          <div className="border rounded p-2 bg-light font-monospace small">
            {clientOutput.map((line, i) => <div key={i}>{line}</div>)}
          </div>
        ) : null}
      </section>

      <section className="panel mt-3">
        <h2 className="h5">Script Execution Logs</h2>
        <div className="table-responsive">
          <table className="table table-sm mb-0">
            <thead>
              <tr>
                <th>Level</th>
                <th>Source</th>
                <th>Message</th>
                <th>Time</th>
              </tr>
            </thead>
            <tbody>
              {logs.map((entry) => (
                <tr key={entry.id}>
                  <td><span className="badge text-bg-light">{entry.level}</span></td>
                  <td className="small">{entry.sourceName}</td>
                  <td className="font-monospace small">{entry.message}</td>
                  <td className="small text-secondary">{entry.createdAt}</td>
                </tr>
              ))}
              {logs.length === 0 ? (
                <tr><td colSpan={4} className="text-secondary small">No script logs yet.</td></tr>
              ) : null}
            </tbody>
          </table>
        </div>
      </section>
    </AppShell>
  );
}
