import { useEffect, useState } from "react";
import {
  applyLeaveRequest,
  checkInAttendance,
  checkOutAttendance,
  fetchAttendanceHistory,
  fetchLeaveRequests,
  fetchRegularizations,
  requestRegularization,
  reviewLeaveRequest,
  reviewRegularization,
} from "../api";
import type { AttendanceLogRecord, LeaveRequestRecord, RegularizationRecord } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function AttendancePage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const today = new Date().toISOString().slice(0, 10);

  const [history, setHistory] = useState<AttendanceLogRecord[]>([]);
  const [leaves, setLeaves] = useState<LeaveRequestRecord[]>([]);
  const [regs, setRegs] = useState<RegularizationRecord[]>([]);

  const [workMode, setWorkMode] = useState("OFFICE");
  const [locationText, setLocationText] = useState("");
  const [coords, setCoords] = useState<{ lat: number; lng: number } | null>(null);
  const [punchNote, setPunchNote] = useState("");

  const [leaveType, setLeaveType] = useState("CASUAL");
  const [startDate, setStartDate] = useState(today);
  const [endDate, setEndDate] = useState(today);
  const [leaveReason, setLeaveReason] = useState("");

  const [regDate, setRegDate] = useState(today);
  const [regIn, setRegIn] = useState("09:00");
  const [regOut, setRegOut] = useState("18:00");
  const [regReason, setRegReason] = useState("");

  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    const [h, l, r] = await Promise.all([
      fetchAttendanceHistory(),
      fetchLeaveRequests(),
      fetchRegularizations(),
    ]);
    setHistory(h);
    setLeaves(l);
    setRegs(r);
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load attendance"));
  }, []);

  const todayRecord = history.find((h) => h.workDate === today) ?? null;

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

  function captureGps() {
    if (!navigator.geolocation) {
      setError("Geolocation is not supported in this browser");
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(5));
        const lng = Number(pos.coords.longitude.toFixed(5));
        setCoords({ lat, lng });
        if (!locationText.trim()) {
          setLocationText(`GPS (${lat}, ${lng})`);
        }
      },
      (err) => setError(`Unable to get GPS location: ${err.message}`),
    );
  }

  function formatDuration(mins: number) {
    if (!mins) return "-";
    const h = Math.floor(mins / 60);
    const m = mins % 60;
    return `${h}h ${m}m`;
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Attendance, Leave &amp; Regularization</h1>
        <p className="text-secondary small mb-0">Daily check-in/check-out, leave applications, and missing-attendance regularization.</p>
      </div>

      <section className="panel mb-3">
        <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
          <div>
            <h2 className="h5 mb-1">1. Daily Attendance ({today})</h2>
            <div className="small text-secondary">
              Status: <strong>{todayRecord?.status ?? "NOT CHECKED IN"}</strong>
              {todayRecord?.workMode ? ` · ${todayRecord.workMode}` : ""}
              {todayRecord?.checkInAt ? ` · In: ${new Date(todayRecord.checkInAt).toLocaleTimeString()}${todayRecord.checkInLocation ? ` (${todayRecord.checkInLocation})` : ""}` : ""}
              {todayRecord?.checkOutAt ? ` · Out: ${new Date(todayRecord.checkOutAt).toLocaleTimeString()}${todayRecord.checkOutLocation ? ` (${todayRecord.checkOutLocation})` : ""}` : ""}
              {todayRecord?.totalMinutes ? ` · Worked: ${formatDuration(todayRecord.totalMinutes)}` : ""}
            </div>
          </div>
          <div className="d-flex gap-2">
            <button
              type="button"
              className="btn btn-accent btn-sm"
              disabled={busy || Boolean(todayRecord?.checkInAt) || !locationText.trim()}
              onClick={() => void runAction(async () => {
                await checkInAttendance({
                  workMode,
                  location: locationText.trim(),
                  latitude: coords?.lat ?? null,
                  longitude: coords?.lng ?? null,
                  note: punchNote.trim(),
                });
                setPunchNote("");
              })}
            >
              Check In
            </button>
            <button
              type="button"
              className="btn btn-outline-primary btn-sm"
              disabled={busy || !todayRecord?.checkInAt || Boolean(todayRecord?.checkOutAt) || !locationText.trim()}
              onClick={() => void runAction(async () => {
                await checkOutAttendance({
                  location: locationText.trim(),
                  latitude: coords?.lat ?? null,
                  longitude: coords?.lng ?? null,
                  note: punchNote.trim(),
                });
                setPunchNote("");
              })}
            >
              Check Out
            </button>
          </div>
        </div>
        <div className="row g-2 mb-3">
          <div className="col-md-2">
            <select className="form-select form-select-sm" value={workMode} onChange={(e) => setWorkMode(e.target.value)} disabled={Boolean(todayRecord?.checkInAt)}>
              <option value="OFFICE">Office</option>
              <option value="REMOTE">Remote / WFH</option>
              <option value="FIELD">Field / Client Site</option>
            </select>
          </div>
          <div className="col-md-4">
            <input
              className="form-control form-control-sm"
              placeholder="Location (required for Check In/Out)"
              value={locationText}
              onChange={(e) => setLocationText(e.target.value)}
            />
          </div>
          <div className="col-md-2">
            <button type="button" className="btn btn-outline-secondary btn-sm w-100" onClick={captureGps}>
              Use GPS
            </button>
          </div>
          <div className="col-md-4">
            <input
              className="form-control form-control-sm"
              placeholder="Note (optional)"
              value={punchNote}
              onChange={(e) => setPunchNote(e.target.value)}
            />
          </div>
        </div>
        <div className="table-responsive">
          <table className="table table-sm mb-0">
            <thead>
              <tr>
                <th>Date</th>
                <th>Mode</th>
                <th>Status</th>
                <th>Check In</th>
                <th>Check Out</th>
                <th>Worked</th>
              </tr>
            </thead>
            <tbody>
              {history.slice(0, 7).map((row) => (
                <tr key={row.id}>
                  <td className="small">{row.workDate}</td>
                  <td className="small">{row.workMode || "OFFICE"}</td>
                  <td><span className="badge text-bg-light">{row.status}</span></td>
                  <td className="small">
                    {row.checkInAt ? new Date(row.checkInAt).toLocaleTimeString() : "-"}
                    {row.checkInLocation ? <div className="text-secondary">{row.checkInLocation}</div> : null}
                  </td>
                  <td className="small">
                    {row.checkOutAt ? new Date(row.checkOutAt).toLocaleTimeString() : "-"}
                    {row.checkOutLocation ? <div className="text-secondary">{row.checkOutLocation}</div> : null}
                  </td>
                  <td className="small">{formatDuration(row.totalMinutes)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <div className="studio-grid">
        <section className="panel">
          <h2 className="h5">2. Apply for Leave</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-4">
              <select className="form-select form-select-sm" value={leaveType} onChange={(e) => setLeaveType(e.target.value)}>
                <option value="CASUAL">Casual Leave</option>
                <option value="SICK">Sick Leave</option>
                <option value="EARNED">Earned Leave</option>
                <option value="UNPAID">Unpaid Leave</option>
              </select>
            </div>
            <div className="col-md-4">
              <input type="date" className="form-control form-control-sm" value={startDate} onChange={(e) => setStartDate(e.target.value)} />
            </div>
            <div className="col-md-4">
              <input type="date" className="form-control form-control-sm" value={endDate} onChange={(e) => setEndDate(e.target.value)} />
            </div>
          </div>
          <input className="form-control form-control-sm mb-2" placeholder="Reason" value={leaveReason} onChange={(e) => setLeaveReason(e.target.value)} />
          <button
            type="button"
            className="btn btn-accent btn-sm mb-3"
            disabled={busy}
            onClick={() => void runAction(async () => {
              await applyLeaveRequest({ leaveType, startDate, endDate, reason: leaveReason });
              setLeaveReason("");
            })}
          >
            Submit Leave
          </button>
          <div className="list-group">
            {leaves.slice(0, 6).map((l) => (
              <div key={l.id} className="list-group-item small d-flex justify-content-between align-items-center">
                <div>
                  <strong>{l.leaveType}</strong> ({l.startDate} → {l.endDate}) · <span className="badge text-bg-light">{l.status}</span>
                  {l.reason ? <div className="text-secondary">{l.reason}</div> : null}
                </div>
                {isAdmin && l.status === "PENDING" ? (
                  <div className="d-flex gap-1">
                    <button type="button" className="btn btn-outline-success btn-sm" onClick={() => void runAction(() => reviewLeaveRequest(l.id, "APPROVED"))}>Approve</button>
                    <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => void runAction(() => reviewLeaveRequest(l.id, "REJECTED"))}>Reject</button>
                  </div>
                ) : null}
              </div>
            ))}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">3. Attendance Regularization</h2>
          <div className="row g-2 mb-2">
            <div className="col-md-4">
              <input type="date" className="form-control form-control-sm" value={regDate} onChange={(e) => setRegDate(e.target.value)} />
            </div>
            <div className="col-md-4">
              <input className="form-control form-control-sm" placeholder="In (09:00)" value={regIn} onChange={(e) => setRegIn(e.target.value)} />
            </div>
            <div className="col-md-4">
              <input className="form-control form-control-sm" placeholder="Out (18:00)" value={regOut} onChange={(e) => setRegOut(e.target.value)} />
            </div>
          </div>
          <input className="form-control form-control-sm mb-2" placeholder="Reason for missing punch" value={regReason} onChange={(e) => setRegReason(e.target.value)} />
          <button
            type="button"
            className="btn btn-outline-primary btn-sm mb-3"
            disabled={busy}
            onClick={() => void runAction(async () => {
              await requestRegularization({ workDate: regDate, requestedCheckIn: regIn, requestedCheckOut: regOut, reason: regReason });
              setRegReason("");
            })}
          >
            Request Regularization
          </button>
          <div className="list-group">
            {regs.slice(0, 6).map((r) => (
              <div key={r.id} className="list-group-item small d-flex justify-content-between align-items-center">
                <div>
                  <strong>{r.workDate}</strong> ({r.requestedCheckIn}–{r.requestedCheckOut}) · <span className="badge text-bg-light">{r.status}</span>
                  {r.reason ? <div className="text-secondary">{r.reason}</div> : null}
                </div>
                {isAdmin && r.status === "PENDING" ? (
                  <div className="d-flex gap-1">
                    <button type="button" className="btn btn-outline-success btn-sm" onClick={() => void runAction(() => reviewRegularization(r.id, "APPROVED"))}>Approve</button>
                    <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => void runAction(() => reviewRegularization(r.id, "REJECTED"))}>Reject</button>
                  </div>
                ) : null}
              </div>
            ))}
          </div>
        </section>
      </div>
    </AppShell>
  );
}
