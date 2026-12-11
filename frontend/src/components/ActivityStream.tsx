import type { AuditEntry } from "../api";

type Props = {
  entries: AuditEntry[];
  labels: Record<string, string>;
};

function titleFor(entry: AuditEntry, labels: Record<string, string>): string {
  if (entry.entryKind === "CREATED") {
    return "Created";
  }
  if (entry.entryKind === "DELETED") {
    return "Deleted";
  }
  if (entry.entryKind === "COMMENT") {
    return labels[entry.fieldName] ?? "Comment";
  }
  if (entry.entryKind === "WORK_NOTE") {
    return labels[entry.fieldName] ?? "Work note";
  }
  return labels[entry.fieldName] ?? entry.fieldName;
}

export function ActivityStream({ entries, labels }: Props) {
  const ordered = [...entries].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  return (
    <aside className="panel sn-activity" aria-label="Activity">
      <h2 className="h6">Activity</h2>
      {ordered.length === 0 ? <p className="text-secondary mb-0">No activity yet.</p> : null}
      {ordered.map((entry) => {
        const note = entry.entryKind === "COMMENT" || entry.entryKind === "WORK_NOTE";
        const lifecycle = entry.entryKind === "CREATED" || entry.entryKind === "DELETED";
        return (
          <article
            className={`sn-activity-item${entry.entryKind === "WORK_NOTE" ? " sn-note-work" : ""}${entry.entryKind === "COMMENT" ? " sn-note-comment" : ""}`}
            key={`${entry.createdAt}-${entry.fieldName}-${entry.entryKind}-${entry.newValue}`}
          >
            <header>
              <strong>{entry.author}</strong>
              <span>{titleFor(entry, labels)}</span>
              <time dateTime={entry.createdAt}>{new Date(entry.createdAt).toLocaleString()}</time>
            </header>
            {lifecycle ? (
              <p>Record {entry.entryKind === "CREATED" ? "created" : "deleted"}</p>
            ) : note ? (
              <p>{entry.newValue}</p>
            ) : (
              <p>
                <span className="sn-was">{entry.oldValue || "empty"}</span>
                <span className="sn-arrow"> → </span>
                <span>{entry.newValue || "empty"}</span>
              </p>
            )}
          </article>
        );
      })}
    </aside>
  );
}
