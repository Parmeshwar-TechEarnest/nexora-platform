import { useEffect, useState } from "react";
import { decideApproval, fetchApprovals, fetchNotifications } from "../api";
import type { Approval, NotificationMessage } from "../api";
import { AppShell } from "../components/AppShell";

export function InboxPage() {
  const [approvals, setApprovals] = useState<Approval[] | null>(null);
  const [notifications, setNotifications] = useState<NotificationMessage[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  function load() {
    Promise.all([fetchApprovals(), fetchNotifications()])
      .then(([loadedApprovals, loadedNotifications]) => {
        setApprovals(loadedApprovals);
        setNotifications(loadedNotifications);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to open the inbox"));
  }

  useEffect(() => {
    load();
  }, []);

  async function choose(approval: Approval, decision: "APPROVED" | "REJECTED") {
    setSaving(true);
    setError(null);
    try {
      await decideApproval(approval.id, decision);
      load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to record the decision");
    } finally {
      setSaving(false);
    }
  }

  return (
    <AppShell>
      <p className="eyebrow">Self-Service</p>
      <h1>Inbox</h1>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="panel mb-4">
        <h2 className="h5">Approvals</h2>
        {approvals && approvals.length === 0 ? <p className="text-secondary mb-0">No approvals are waiting for you.</p> : null}
        <ul className="mb-0">
          {approvals?.map((approval) => (
            <li className="mb-3" key={approval.id}>
              <strong>{approval.flowName}</strong>
              <div className="text-secondary">Asked {new Date(approval.askedAt).toLocaleString()}</div>
              <div>{approval.decision}{approval.decidedAt ? ` ${new Date(approval.decidedAt).toLocaleString()}` : ""}</div>
              {approval.decision === "PENDING" ? (
                <div className="mt-2">
                  <button className="btn btn-accent btn-sm me-2" type="button" disabled={saving} onClick={() => choose(approval, "APPROVED")}>Approve</button>
                  <button className="btn btn-outline-secondary btn-sm" type="button" disabled={saving} onClick={() => choose(approval, "REJECTED")}>Reject</button>
                </div>
              ) : null}
            </li>
          ))}
        </ul>
      </section>
      <section className="panel">
        <h2 className="h5">Notifications</h2>
        {notifications && notifications.length === 0 ? <p className="text-secondary mb-0">No notifications yet.</p> : null}
        <ul className="mb-0">
          {notifications?.map((message) => (
            <li className="mb-3" key={message.id}>
              <strong>{message.subject}</strong>
              <div>{message.body}</div>
              <div className="text-secondary">
                {new Date(message.createdAt).toLocaleString()}
                {message.emailedAt
                  ? ` · Emailed ${new Date(message.emailedAt).toLocaleString()}`
                  : " · In-app only (email not sent)"}
              </div>
            </li>
          ))}
        </ul>
      </section>
    </AppShell>
  );
}
