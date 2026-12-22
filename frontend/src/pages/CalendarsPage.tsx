import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";
import {
  calculateBusinessBreach,
  createBusinessCalendar,
  fetchBusinessCalendars,
} from "../api";
import type { BusinessCalendarRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function CalendarsPage() {
  const { user } = useAuth();
  const [calendars, setCalendars] = useState<BusinessCalendarRecord[]>([]);
  const [name, setName] = useState("");
  const [timezone, setTimezone] = useState("UTC");
  const [workDays, setWorkDays] = useState("MON,TUE,WED,THU,FRI");
  const [startHour, setStartHour] = useState(9);
  const [endHour, setEndHour] = useState(17);
  const [holidaysCsv, setHolidaysCsv] = useState("2026-01-01,2026-12-25");

  const [selectedCalId, setSelectedCalId] = useState("");
  const [startIso, setStartIso] = useState(new Date().toISOString());
  const [durationMinutes, setDurationMinutes] = useState(240);
  const [breachResult, setBreachResult] = useState<string | null>(null);

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const list = await fetchBusinessCalendars();
    setCalendars(list);
    if (!selectedCalId && list.length > 0) {
      setSelectedCalId(list[0].id);
    }
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") return;
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load calendars"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function handleCreate() {
    if (!name.trim()) return;
    setBusy(true);
    setError(null);
    try {
      const created = await createBusinessCalendar({
        name: name.trim(),
        timezone: timezone.trim(),
        workDays: workDays.trim(),
        startHour,
        endHour,
        holidaysCsv: holidaysCsv.trim(),
      });
      setName("");
      setSelectedCalId(created.id);
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create calendar");
    } finally {
      setBusy(false);
    }
  }

  async function handleCalculate() {
    if (!selectedCalId) return;
    setBusy(true);
    setError(null);
    try {
      const res = await calculateBusinessBreach({ calendarId: selectedCalId, startIso, durationMinutes });
      setBreachResult(`${res.calendarName} → Breach at ${res.breachAtIso}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to calculate breach time");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Business Calendars & SLA Duration</h1>
        <p className="text-secondary small mb-0">Configure working hours, holidays, timezones, and test SLA breach calculations.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">Calendars</h2>
          <div className="list-group mb-3">
            {calendars.map((c) => (
              <div key={c.id} className="list-group-item small">
                <strong>{c.name}</strong> ({c.timezone}) · {c.workDays} · {c.startHour}:00–{c.endHour}:00
                {c.holidaysCsv ? <div className="text-secondary">Holidays: {c.holidaysCsv}</div> : null}
              </div>
            ))}
            {calendars.length === 0 ? <div className="text-secondary small">No business calendars yet.</div> : null}
          </div>

          <h3 className="h6">New Calendar</h3>
          <div className="row g-2 mb-2">
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Calendar name" value={name} onChange={(e) => setName(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Timezone (e.g. UTC)" value={timezone} onChange={(e) => setTimezone(e.target.value)} />
            </div>
            <div className="col-md-6">
              <input className="form-control form-control-sm" placeholder="Work days" value={workDays} onChange={(e) => setWorkDays(e.target.value)} />
            </div>
            <div className="col-md-3">
              <input type="number" className="form-control form-control-sm" value={startHour} onChange={(e) => setStartHour(Number(e.target.value))} />
            </div>
            <div className="col-md-3">
              <input type="number" className="form-control form-control-sm" value={endHour} onChange={(e) => setEndHour(Number(e.target.value))} />
            </div>
          </div>
          <input className="form-control form-control-sm mb-2" placeholder="Holidays (YYYY-MM-DD,...)" value={holidaysCsv} onChange={(e) => setHolidaysCsv(e.target.value)} />
          <button type="button" className="btn btn-accent btn-sm" disabled={busy || !name.trim()} onClick={() => void handleCreate()}>
            Create calendar
          </button>
        </section>

        <section className="panel">
          <h2 className="h5">SLA Business-Duration Calculator</h2>
          <div className="mb-2">
            <label className="form-label" htmlFor="cal-select">Calendar</label>
            <select id="cal-select" className="form-select form-select-sm" value={selectedCalId} onChange={(e) => setSelectedCalId(e.target.value)}>
              {calendars.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </div>
          <div className="mb-2">
            <label className="form-label" htmlFor="cal-start">Start (ISO-8601)</label>
            <input id="cal-start" className="form-control form-control-sm" value={startIso} onChange={(e) => setStartIso(e.target.value)} />
          </div>
          <div className="mb-2">
            <label className="form-label" htmlFor="cal-dur">Duration (minutes)</label>
            <input id="cal-dur" type="number" min={1} className="form-control form-control-sm" value={durationMinutes} onChange={(e) => setDurationMinutes(Number(e.target.value))} />
          </div>
          <button type="button" className="btn btn-outline-primary btn-sm mb-3" disabled={busy || !selectedCalId} onClick={() => void handleCalculate()}>
            Calculate breach time
          </button>
          {breachResult ? <div className="alert alert-info small mb-0">{breachResult}</div> : null}
        </section>
      </div>
    </AppShell>
  );
}
