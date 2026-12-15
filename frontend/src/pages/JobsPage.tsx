import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import { createJob, fetchJobs, runJobNow } from "../api";
import type { ScheduledJob } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const empty = {
  name: "",
  scheduleKind: "DAILY" as "DAILY" | "EVERY_MINUTES",
  hour: "0",
  minute: "0",
  everyMinutes: "5",
  action: "RECORD_RUN" as "RECORD_RUN" | "WRITE_PROPERTY" | "HRIS_PULL",
  actionDetail: "",
};

export function JobsPage() {
  const { user } = useAuth();
  const [jobs, setJobs] = useState<ScheduledJob[]>([]);
  const [draft, setDraft] = useState(empty);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [runningId, setRunningId] = useState<string | null>(null);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchJobs()
      .then(setJobs)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load jobs"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await createJob({
        name: draft.name.trim(),
        scheduleKind: draft.scheduleKind,
        hour: draft.scheduleKind === "DAILY" ? Number(draft.hour) : undefined,
        minute: draft.scheduleKind === "DAILY" ? Number(draft.minute) : undefined,
        everyMinutes: draft.scheduleKind === "EVERY_MINUTES" ? Number(draft.everyMinutes) : undefined,
        action: draft.action,
        actionDetail: draft.action === "WRITE_PROPERTY" || draft.action === "HRIS_PULL"
          ? draft.actionDetail.trim()
          : undefined,
      });
      setJobs((current) => [...current, saved].sort((left, right) => left.name.localeCompare(right.name)));
      setDraft(empty);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the job");
    } finally {
      setSaving(false);
    }
  }

  async function onRunNow(jobId: string) {
    setRunningId(jobId);
    setError(null);
    try {
      const updated = await runJobNow(jobId);
      setJobs((current) => current.map((job) => (job.id === updated.id ? updated : job)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to run the job");
    } finally {
      setRunningId(null);
    }
  }

  function describeSchedule(job: ScheduledJob) {
    if (job.scheduleKind === "EVERY_MINUTES") {
      return `Every ${job.everyMinutes} minute${job.everyMinutes === 1 ? "" : "s"}`;
    }
    return `${String(job.hour).padStart(2, "0")}:${String(job.minute).padStart(2, "0")} UTC each day`;
  }

  function describeAction(job: ScheduledJob) {
    if (job.action === "WRITE_PROPERTY") {
      return `Write property ${job.actionDetail}`;
    }
    if (job.action === "HRIS_PULL") {
      return `HRIS pull ${job.actionDetail}`;
    }
    return "Record the run";
  }

  function describeLast(job: ScheduledJob) {
    if (!job.lastRanAt) {
      return "No runs yet";
    }
    const when = new Date(job.lastRanAt).toLocaleString();
    if (job.lastSucceeded) {
      return `Last run succeeded at ${when}`;
    }
    return `Last run failed at ${when}`;
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>Scheduled jobs</h1>
        </div>
        <p className="hr-banner-note">Choose a repeating schedule and an action. Failed daily jobs can retry the same day. Run now records a run immediately. Recent history keeps the last twenty runs.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="panel">
        <form className="row g-2 align-items-end" onSubmit={(event) => void onSubmit(event)}>
          <div className="col-md-4">
            <label className="form-label" htmlFor="job-name">Name</label>
            <input id="job-name" className="form-control form-control-sm" value={draft.name} onChange={(event) => setDraft({ ...draft, name: event.target.value })} />
          </div>
          <div className="col-md-3">
            <label className="form-label" htmlFor="job-schedule">Schedule</label>
            <select
              id="job-schedule"
              className="form-select form-select-sm"
              value={draft.scheduleKind}
              onChange={(event) => setDraft({ ...draft, scheduleKind: event.target.value as "DAILY" | "EVERY_MINUTES" })}
            >
              <option value="DAILY">Once each day (UTC)</option>
              <option value="EVERY_MINUTES">Every N minutes</option>
            </select>
          </div>
          {draft.scheduleKind === "DAILY" ? (
            <>
              <div className="col-md-1">
                <label className="form-label" htmlFor="job-hour">Hour</label>
                <input id="job-hour" className="form-control form-control-sm" type="number" min={0} max={23} value={draft.hour} onChange={(event) => setDraft({ ...draft, hour: event.target.value })} />
              </div>
              <div className="col-md-1">
                <label className="form-label" htmlFor="job-minute">Minute</label>
                <input id="job-minute" className="form-control form-control-sm" type="number" min={0} max={59} value={draft.minute} onChange={(event) => setDraft({ ...draft, minute: event.target.value })} />
              </div>
            </>
          ) : (
            <div className="col-md-2">
              <label className="form-label" htmlFor="job-every">Minutes</label>
              <input id="job-every" className="form-control form-control-sm" type="number" min={1} max={1440} value={draft.everyMinutes} onChange={(event) => setDraft({ ...draft, everyMinutes: event.target.value })} />
            </div>
          )}
          <div className="col-md-3">
            <label className="form-label" htmlFor="job-action">Action</label>
            <select
              id="job-action"
              className="form-select form-select-sm"
              value={draft.action}
              onChange={(event) => setDraft({ ...draft, action: event.target.value as "RECORD_RUN" | "WRITE_PROPERTY" | "HRIS_PULL" })}
            >
              <option value="RECORD_RUN">Record the run</option>
              <option value="WRITE_PROPERTY">Write a system property</option>
              <option value="HRIS_PULL">HRIS pull</option>
            </select>
          </div>
          {draft.action === "WRITE_PROPERTY" ? (
            <div className="col-md-3">
              <label className="form-label" htmlFor="job-property">Property name</label>
              <input
                id="job-property"
                className="form-control form-control-sm"
                placeholder="job.last.run"
                value={draft.actionDetail}
                onChange={(event) => setDraft({ ...draft, actionDetail: event.target.value })}
              />
            </div>
          ) : null}
          {draft.action === "HRIS_PULL" ? (
            <div className="col-md-3">
              <label className="form-label" htmlFor="job-connector">Connector id</label>
              <input
                id="job-connector"
                className="form-control form-control-sm"
                placeholder="HRIS connector UUID"
                value={draft.actionDetail}
                onChange={(event) => setDraft({ ...draft, actionDetail: event.target.value })}
              />
            </div>
          ) : null}
          <div className="col-md-2">
            <button className="btn btn-accent btn-sm" type="submit" disabled={saving}>Add job</button>
          </div>
        </form>
      </section>
      <section className="panel">
        {jobs.length === 0 ? <p className="text-secondary mb-0">No jobs yet.</p> : null}
        <ul className="hr-cases">
          {jobs.map((job) => (
            <li key={job.id}>
              <div className="d-flex justify-content-between gap-2 align-items-start">
                <div>
                  <strong>{job.name}</strong>
                  <span className="hr-case-for">{describeSchedule(job)} · {describeAction(job)}</span>
                  <p className={`mb-1 ${job.lastSucceeded === false ? "text-danger" : "text-secondary"}`}>
                    {describeLast(job)}
                    {job.failedRunCount > 0 ? ` · ${job.failedRunCount} failed run${job.failedRunCount === 1 ? "" : "s"}` : ""}
                  </p>
                </div>
                <button
                  className="btn btn-outline-secondary btn-sm"
                  type="button"
                  disabled={runningId === job.id}
                  onClick={() => void onRunNow(job.id)}
                >
                  {runningId === job.id ? "Running…" : "Run now"}
                </button>
              </div>
              {job.runs.length === 0 ? <p className="text-secondary mb-0">No runs yet.</p> : (
                <ul>
                  {job.runs.map((run) => (
                    <li key={run.id} className={run.succeeded ? undefined : "text-danger"}>
                      {run.name} {run.succeeded ? "succeeded" : "failed"} at {new Date(run.ranAt).toLocaleString()}
                      {run.detail ? ` — ${run.detail}` : ""}
                    </li>
                  ))}
                </ul>
              )}
            </li>
          ))}
        </ul>
      </section>
    </AppShell>
  );
}
