import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  createAssignmentRule,
  fetchAssignmentRules,
  fetchTables,
  testAssignmentRouting,
} from "../api";
import type { AssignmentRuleRecord, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function AssignmentRulesPage() {
  const { user } = useAuth();
  const [rules, setRules] = useState<AssignmentRuleRecord[]>([]);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [name, setName] = useState("");
  const [tableId, setTableId] = useState("");
  const [condField, setCondField] = useState("priority");
  const [condValue, setCondValue] = useState("1");
  const [strategy, setStrategy] = useState("ROUND_ROBIN");
  const [targetGroup, setTargetGroup] = useState("IT");
  const [skill, setSkill] = useState("");
  const [priorityOrder, setPriorityOrder] = useState(100);
  const [testValue, setTestValue] = useState("1");
  const [testResult, setTestResult] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [r, t] = await Promise.all([fetchAssignmentRules(), fetchTables()]);
    setRules(r);
    setTables(t);
    if (!tableId && t.length > 0) setTableId(t[0].id);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") return;
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load rules"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleCreate() {
    if (!name.trim() || !tableId) return;
    setBusy(true);
    setError(null);
    try {
      await createAssignmentRule({
        name: name.trim(),
        tableId,
        conditionField: condField.trim(),
        conditionValue: condValue.trim(),
        strategy,
        targetGroup: targetGroup.trim(),
        requiredSkill: skill.trim(),
        priorityOrder,
      });
      setName("");
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save rule");
    } finally {
      setBusy(false);
    }
  }

  async function handleTest() {
    if (!tableId) return;
    setBusy(true);
    setError(null);
    try {
      const res = await testAssignmentRouting({ tableId, fieldValue: testValue });
      setTestResult(
        res.matched
          ? `Matched "${res.ruleName}" (${res.strategy}) → Group: ${res.targetGroup || "-"} · Assigned: ${res.assignedUser}`
          : res.assignedUser,
      );
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Routing test failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Assignment &amp; Routing Engine</h1>
        <p className="text-secondary small mb-0">Round-robin, load-based, and skill-based assignment rules with live routing tester.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Assignment Rules</h2>
          <div className="list-group mb-3">
            {rules.map((r) => (
              <div key={r.id} className="list-group-item small">
                <strong>{r.name}</strong> · <span className="badge text-bg-light">{r.strategy}</span> · Order {r.priorityOrder}
                <div className="text-secondary">
                  {r.conditionField ? `When ${r.conditionField} = ${r.conditionValue} · ` : ""}
                  Group: {r.targetGroup || "-"} {r.requiredSkill ? `· Skill: ${r.requiredSkill}` : ""}
                  {r.lastAssignedUser ? ` · Last: ${r.lastAssignedUser}` : ""}
                </div>
              </div>
            ))}
            {rules.length === 0 ? <div className="text-secondary small">No assignment rules yet.</div> : null}
          </div>

          <h3 className="h6">Test Routing</h3>
          <div className="d-flex gap-2 mb-2">
            <input className="form-control form-control-sm" value={testValue} onChange={(e) => setTestValue(e.target.value)} placeholder="Condition value" />
            <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy || !tableId} onClick={() => void handleTest()}>
              Run Test
            </button>
          </div>
          {testResult ? <div className="alert alert-info small mb-0">{testResult}</div> : null}
        </section>

        <section className="panel">
          <h2 className="h5">New Assignment Rule</h2>
          <input className="form-control form-control-sm mb-2" placeholder="Rule name" value={name} onChange={(e) => setName(e.target.value)} />
          <select className="form-select form-select-sm mb-2" value={tableId} onChange={(e) => setTableId(e.target.value)}>
            {tables.map((t) => <option key={t.id} value={t.id}>{t.label}</option>)}
          </select>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Condition field" value={condField} onChange={(e) => setCondField(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Condition value" value={condValue} onChange={(e) => setCondValue(e.target.value)} />
            </div>
          </div>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <select className="form-select form-select-sm" value={strategy} onChange={(e) => setStrategy(e.target.value)}>
                <option value="ROUND_ROBIN">ROUND_ROBIN</option>
                <option value="LOAD_BASED">LOAD_BASED</option>
                <option value="SKILL_BASED">SKILL_BASED</option>
                <option value="GROUP_DEFAULT">GROUP_DEFAULT</option>
              </select>
            </div>
            <div className="col-md-6">
              <input type="number" className="form-control form-control-sm" placeholder="Order" value={priorityOrder} onChange={(e) => setPriorityOrder(Number(e.target.value))} />
            </div>
          </div>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Target group" value={targetGroup} onChange={(e) => setTargetGroup(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Required skill (optional)" value={skill} onChange={(e) => setSkill(e.target.value)} />
            </div>
          </div>
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !name.trim() || !tableId} onClick={() => void handleCreate()}>
            Save Rule
          </button>
        </section>
      </div>
    </AppShell>
  );
}
