import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  createRoleInheritance,
  debugAccess,
  fetchImpersonations,
  fetchPeople,
  fetchRoleInheritances,
  fetchTempPermissions,
  grantTempPermission,
  recordImpersonation,
} from "../api";
import type {
  AccessDebugResult,
  DirectoryPerson,
  ImpersonationAuditRecord,
  RoleInheritanceRecord,
  TempPermissionRecord,
} from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function SecurityPage() {
  const { user } = useAuth();
  const [users, setUsers] = useState<DirectoryPerson[]>([]);
  const [roles, setRoles] = useState<RoleInheritanceRecord[]>([]);
  const [impersonations, setImpersonations] = useState<ImpersonationAuditRecord[]>([]);
  const [tempPerms, setTempPerms] = useState<TempPermissionRecord[]>([]);

  const [parentRole, setParentRole] = useState("ADMIN");
  const [childRole, setChildRole] = useState("KNOWLEDGE_ADMIN");
  const [selectedUserId, setSelectedUserId] = useState("");
  const [tempRole, setTempRole] = useState("ADMIN");
  const [tempMinutes, setTempMinutes] = useState(60);
  const [debugTable, setDebugTable] = useState("Incident");
  const [debugOp, setDebugOp] = useState("READ");
  const [debugResult, setDebugResult] = useState<AccessDebugResult | null>(null);

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [u, r, i, t] = await Promise.all([
      fetchPeople(),
      fetchRoleInheritances(),
      fetchImpersonations(),
      fetchTempPermissions(),
    ]);
    setUsers(u);
    setRoles(r);
    setImpersonations(i);
    setTempPerms(t);
    if (!selectedUserId && u.length > 0) {
      setSelectedUserId(u[0].id);
    }
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load security data"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleAddRole() {
    setBusy(true);
    setError(null);
    try {
      await createRoleInheritance(parentRole, childRole);
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to add role inheritance");
    } finally {
      setBusy(false);
    }
  }

  async function handleImpersonate() {
    if (!selectedUserId) return;
    setBusy(true);
    setError(null);
    try {
      await recordImpersonation(selectedUserId);
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to record impersonation");
    } finally {
      setBusy(false);
    }
  }

  async function handleGrantTemp() {
    if (!selectedUserId) return;
    setBusy(true);
    setError(null);
    try {
      await grantTempPermission({ userId: selectedUserId, roleName: tempRole, durationMinutes: tempMinutes });
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to grant temporary permission");
    } finally {
      setBusy(false);
    }
  }

  async function handleDebug() {
    if (!selectedUserId) return;
    setBusy(true);
    setError(null);
    try {
      const res = await debugAccess({ userId: selectedUserId, tableName: debugTable, operation: debugOp });
      setDebugResult(res);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to debug access");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Access & Identity Depth (SEC-1…4)</h1>
        <p className="text-secondary small mb-0">Role inheritance, impersonation audit, temporary permissions, and access debugger.</p>
      </div>

      <div className="studio-grid mb-3">
        <section className="panel">
          <h2 className="h5">1. Role Inheritance (SEC-1)</h2>
          <div className="list-group mb-3">
            {roles.map((r) => (
              <div key={r.id} className="list-group-item small">
                <code>{r.parentRole}</code> inherits <code>{r.childRole}</code>
              </div>
            ))}
            {roles.length === 0 ? <div className="text-secondary small">No role inheritance rules yet.</div> : null}
          </div>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" value={parentRole} onChange={(e) => setParentRole(e.target.value)} placeholder="Parent role" />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" value={childRole} onChange={(e) => setChildRole(e.target.value)} placeholder="Child role" />
            </div>
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy} onClick={() => void handleAddRole()}>
            Add inheritance
          </button>
        </section>

        <section className="panel">
          <h2 className="h5">2. Impersonation Audit (SEC-2)</h2>
          <div className="mb-2">
            <select className="form-select form-select-sm mb-2" value={selectedUserId} onChange={(e) => setSelectedUserId(e.target.value)}>
              {users.map((u) => (
                <option key={u.id} value={u.id}>{u.displayName} ({u.username} · {u.roles.join(", ")})</option>
              ))}
            </select>
            <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy || !selectedUserId} onClick={() => void handleImpersonate()}>
              Impersonate & Log Audit
            </button>
          </div>
          <div className="list-group">
            {impersonations.slice(0, 6).map((imp) => (
              <div key={imp.id} className="list-group-item small">
                <strong>{imp.adminUsername}</strong> → <strong>{imp.targetUsername}</strong>
                <div className="text-secondary">{imp.startedAt}</div>
              </div>
            ))}
            {impersonations.length === 0 ? <div className="text-secondary small">No impersonations logged yet.</div> : null}
          </div>
        </section>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">3. Temporary Permissions (SEC-3)</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" value={tempRole} onChange={(e) => setTempRole(e.target.value)} placeholder="Role name" />
            </div>
            <div className="col-md-6">
              <input type="number" min={1} className="form-control form-control-sm" value={tempMinutes} onChange={(e) => setTempMinutes(Number(e.target.value))} />
            </div>
          </div>
          <button type="button" className="btn btn-outline-primary btn-sm mb-3" disabled={busy || !selectedUserId} onClick={() => void handleGrantTemp()}>
            Grant temporary role
          </button>
          <div className="list-group">
            {tempPerms.slice(0, 6).map((tp) => (
              <div key={tp.id} className="list-group-item small">
                <code>{tp.roleName}</code> · expires {tp.expiresAt}
              </div>
            ))}
            {tempPerms.length === 0 ? <div className="text-secondary small">No temporary permissions yet.</div> : null}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">4. Access Debugger (SEC-4)</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" value={debugTable} onChange={(e) => setDebugTable(e.target.value)} placeholder="Table" />
            </div>
            <div className="col-md-6">
              <select className="form-select form-select-sm" value={debugOp} onChange={(e) => setDebugOp(e.target.value)}>
                <option value="READ">READ</option>
                <option value="WRITE">WRITE</option>
                <option value="DELETE">DELETE</option>
              </select>
            </div>
          </div>
          <button type="button" className="btn btn-accent btn-sm mb-3" disabled={busy || !selectedUserId} onClick={() => void handleDebug()}>
            Debug access
          </button>
          {debugResult ? (
            <div className="border rounded p-2 bg-light small">
              <div className="fw-semibold mb-1">
                {debugResult.username}: {debugResult.allowed ? "ALLOWED" : "DENIED"}
              </div>
              {debugResult.reasons.map((r, idx) => (
                <div key={idx}>{r}</div>
              ))}
            </div>
          ) : null}
        </section>
      </div>
    </AppShell>
  );
}
