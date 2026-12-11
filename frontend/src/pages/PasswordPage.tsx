import { useState } from "react";
import type { FormEvent } from "react";
import { changePassword } from "../api";
import { AppShell } from "../components/AppShell";

export function PasswordPage() {
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [again, setAgain] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaved(false);
    if (newPassword !== again) {
      setError("Enter the same password again");
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await changePassword(currentPassword, newPassword);
      setCurrentPassword("");
      setNewPassword("");
      setAgain("");
      setSaved(true);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to change the password");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AppShell>
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Self-Service</p>
          <h1>Password</h1>
        </div>
        <p className="hr-banner-note">Enter the current password, then a new one of at least 8 characters.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {saved ? <div className="alert alert-success">The password is changed.</div> : null}
      <form className="panel" onSubmit={onSubmit}>
        <div className="mb-3">
          <label className="form-label" htmlFor="current-password">Current password</label>
          <input id="current-password" className="form-control" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} required />
        </div>
        <div className="mb-3">
          <label className="form-label" htmlFor="new-password">New password</label>
          <input id="new-password" className="form-control" type="password" autoComplete="new-password" minLength={8} value={newPassword} onChange={(event) => setNewPassword(event.target.value)} required />
        </div>
        <div className="mb-3">
          <label className="form-label" htmlFor="new-password-again">New password again</label>
          <input id="new-password-again" className="form-control" type="password" autoComplete="new-password" minLength={8} value={again} onChange={(event) => setAgain(event.target.value)} required />
        </div>
        <button className="btn btn-accent" type="submit" disabled={submitting}>{submitting ? "Saving…" : "Change password"}</button>
      </form>
    </AppShell>
  );
}
