import { Link } from "react-router-dom";

export type AgentCase = {
  id: string;
  number: string;
  subject: string;
  state: string;
  center: string;
  openedFor: string;
  assignedTo: string;
  assignedToName: string;
};

type QueueKey =
  | "my-work"
  | "unassigned"
  | "sla-breach"
  | "center:General"
  | "center:Payroll"
  | "center:Employee relations"
  | "open";

const centerLabel: Record<string, string> = {
  General: "General HR",
  Payroll: "Payroll",
  "Employee relations": "Employee relations",
};

const queues: Array<{ key: QueueKey; label: string }> = [
  { key: "my-work", label: "My work" },
  { key: "unassigned", label: "Unassigned" },
  { key: "sla-breach", label: "SLA breach" },
  { key: "center:General", label: "General" },
  { key: "center:Payroll", label: "Payroll" },
  { key: "center:Employee relations", label: "Employee relations" },
  { key: "open", label: "All open" },
];

type Props = {
  tableId: string;
  cases: AgentCase[];
  selfId: string;
  breachedIds: Set<string>;
  queue: QueueKey;
  onQueue: (queue: QueueKey) => void;
};

export function HrAgentQueues({ tableId, cases, selfId, breachedIds, queue, onQueue }: Props) {
  const open = cases.filter((row) => row.state !== "Closed");
  const counts: Record<QueueKey, number> = {
    "my-work": open.filter((row) => row.assignedTo === selfId).length,
    unassigned: open.filter((row) => !row.assignedTo).length,
    "sla-breach": open.filter((row) => breachedIds.has(row.id)).length,
    "center:General": open.filter((row) => row.center === "General").length,
    "center:Payroll": open.filter((row) => row.center === "Payroll").length,
    "center:Employee relations": open.filter((row) => row.center === "Employee relations").length,
    open: open.length,
  };

  const rows = open.filter((row) => {
    switch (queue) {
      case "my-work":
        return row.assignedTo === selfId;
      case "unassigned":
        return !row.assignedTo;
      case "sla-breach":
        return breachedIds.has(row.id);
      case "center:General":
      case "center:Payroll":
      case "center:Employee relations":
        return row.center === queue.slice("center:".length);
      default:
        return true;
    }
  });

  return (
    <section className="hr-panel" aria-label="HR agent queues">
      <div className="hr-panel-head">
        <h2>Queues</h2>
      </div>
      <div className="hr-queues" role="tablist" aria-label="Case queues">
        {queues.map((entry) => (
          <button
            key={entry.key}
            type="button"
            role="tab"
            aria-selected={queue === entry.key}
            className={queue === entry.key ? "is-active" : undefined}
            onClick={() => onQueue(entry.key)}
          >
            {entry.label}
            <span className="sn-count">{counts[entry.key]}</span>
          </button>
        ))}
      </div>
      {rows.length === 0 ? (
        <p className="text-secondary mb-0">
          {queue === "sla-breach" ? "No open cases past their reply SLA." : "Nothing in this queue."}
        </p>
      ) : (
        <ul className="hr-cases">
          {rows.map((hrCase) => (
            <li key={hrCase.id}>
              <Link to={`/tables/${tableId}?open=${hrCase.id}`}>
                <span className="hr-case-top">
                  <span className="hr-case-number">{hrCase.number}</span>
                  <span className={`status-pill hr-state-${hrCase.state.toLowerCase().replaceAll(" ", "_")}`}>{hrCase.state}</span>
                  {breachedIds.has(hrCase.id) ? <span className="status-pill hr-sla-breach">SLA</span> : null}
                </span>
                <strong>{hrCase.subject}</strong>
                <span className="hr-case-for">
                  {hrCase.openedFor || "Unknown person"}
                  {hrCase.center ? ` · ${centerLabel[hrCase.center] ?? hrCase.center}` : ""}
                  {` · ${hrCase.assignedToName || "Unassigned"}`}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export type { QueueKey };
