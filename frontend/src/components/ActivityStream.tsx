import { useMemo, useState } from "react";
import type { AuditEntry } from "../api";

type Filter = "all" | "comments" | "work_notes" | "changes";

type Props = {
  entries: AuditEntry[];
  labels: Record<string, string>;
  canComment?: boolean;
  canWorkNote?: boolean;
  pending?: boolean;
  onPost?: (kind: "COMMENT" | "WORK_NOTE", body: string) => Promise<void>;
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

function matchesFilter(entry: AuditEntry, filter: Filter): boolean {
  if (filter === "all") {
    return true;
  }
  if (filter === "comments") {
    return entry.entryKind === "COMMENT";
  }
  if (filter === "work_notes") {
    return entry.entryKind === "WORK_NOTE";
  }
  return entry.entryKind !== "COMMENT" && entry.entryKind !== "WORK_NOTE";
}

export function ActivityStream({
  entries,
  labels,
  canComment = false,
  canWorkNote = false,
  pending = false,
  onPost,
}: Props) {
  const [filter, setFilter] = useState<Filter>("all");
  const [kind, setKind] = useState<"COMMENT" | "WORK_NOTE">(canComment ? "COMMENT" : "WORK_NOTE");
  const [draft, setDraft] = useState("");
  const [message, setMessage] = useState<string | null>(null);
  const [posting, setPosting] = useState(false);

  const ordered = useMemo(
    () => [...entries].sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
    [entries],
  );
  const visible = ordered.filter((entry) => matchesFilter(entry, filter));
  const canCompose = Boolean(onPost) && (canComment || canWorkNote);

  async function submit() {
    if (!onPost || draft.trim() === "") {
      setMessage("Enter a note to post");
      return;
    }
    const postKind = !canComment ? "WORK_NOTE" : !canWorkNote ? "COMMENT" : kind;
    setPosting(true);
    setMessage(null);
    try {
      await onPost(postKind, draft.trim());
      setDraft("");
    } catch (caught) {
      setMessage(caught instanceof Error ? caught.message : "Unable to post the note");
    } finally {
      setPosting(false);
    }
  }

  return (
    <aside className="activity-panel panel sn-activity" aria-label="Activity" data-activity-stream="true">
      <div className="activity-panel-head">
        <h2 className="h6 mb-0">Activity</h2>
        <span className="activity-count">{ordered.length}</span>
      </div>

      <div className="activity-filters" role="tablist" aria-label="Activity filters" data-activity-filters="true">
        {(
          [
            { id: "all", label: "All" },
            { id: "comments", label: "Comments" },
            { id: "work_notes", label: "Work notes" },
            { id: "changes", label: "Field history" },
          ] as const
        ).map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            className={filter === item.id ? "is-active" : undefined}
            aria-selected={filter === item.id}
            onClick={() => setFilter(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>

      {canCompose ? (
        <div className="activity-compose" data-activity-compose="true">
          {canComment && canWorkNote ? (
            <div className="activity-compose-kind" role="group" aria-label="Note type">
              <button type="button" className={kind === "COMMENT" ? "is-active" : undefined} onClick={() => setKind("COMMENT")}>
                Comment
              </button>
              <button type="button" className={kind === "WORK_NOTE" ? "is-active" : undefined} onClick={() => setKind("WORK_NOTE")}>
                Work note
              </button>
            </div>
          ) : (
            <p className="activity-compose-label">{canWorkNote && !canComment ? "Work note" : "Comment"}</p>
          )}
          <textarea
            className="form-control form-control-sm"
            rows={3}
            aria-label="Activity note"
            placeholder={kind === "WORK_NOTE" || (!canComment && canWorkNote) ? "Add a work note…" : "Add a comment…"}
            value={draft}
            disabled={posting || pending}
            onChange={(event) => setDraft(event.target.value)}
          />
          <button
            className="btn btn-accent btn-sm"
            type="button"
            disabled={posting || pending || draft.trim() === ""}
            onClick={() => void submit()}
          >
            {posting ? "Posting…" : "Post"}
          </button>
          {message ? <p className="activity-compose-error mb-0">{message}</p> : null}
        </div>
      ) : null}

      <div className="activity-feed">
        {visible.length === 0 ? (
          <p className="text-secondary mb-0 activity-empty">
            {filter === "all" ? "No activity yet." : `No ${filter === "changes" ? "field changes" : filter.replace("_", " ")} yet.`}
          </p>
        ) : null}
        {visible.map((entry) => {
          const note = entry.entryKind === "COMMENT" || entry.entryKind === "WORK_NOTE";
          const lifecycle = entry.entryKind === "CREATED" || entry.entryKind === "DELETED";
          return (
            <article
              className={`sn-activity-item${entry.entryKind === "WORK_NOTE" ? " sn-note-work" : ""}${entry.entryKind === "COMMENT" ? " sn-note-comment" : ""}${lifecycle ? " sn-note-lifecycle" : ""}`}
              key={`${entry.createdAt}-${entry.fieldName}-${entry.entryKind}-${entry.newValue}`}
              data-activity-kind={entry.entryKind ?? "CHANGE"}
            >
              <header>
                <strong>{entry.author}</strong>
                <span className="activity-kind-label">{titleFor(entry, labels)}</span>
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
      </div>
    </aside>
  );
}
