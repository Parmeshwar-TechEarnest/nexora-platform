import { useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { operatorLogin } from "../api";

export function OperatorLoginPage() {
  const navigate = useNavigate();
  const [username, setUsername] = useState("operator");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await operatorLogin(username.trim(), password);
      navigate("/operator");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Invalid username or password");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="sign-in-shell">
      <form className="sign-in-card shadow-sm border" onSubmit={onSubmit}>
        <div className="d-flex justify-content-between align-items-center mb-3">
          <div className="brand-mark" aria-hidden="true">
            N
          </div>
          <span className="badge text-bg-dark">Operator Control Plane</span>
        </div>
        <h1 className="h4 mb-1">Instance Manager</h1>
        <p className="text-secondary small mb-4">Sign in as a platform operator to provision organizations, environments, and subscriptions.</p>
        {error ? (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        ) : null}
        <div className="mb-3">
          <label className="form-label" htmlFor="operator-username">
            Operator username
          </label>
          <input
            id="operator-username"
            className="form-control"
            autoComplete="username"
            value={username}
            onChange={(event) => setUsername(event.target.value)}
            required
          />
        </div>
        <div className="mb-4">
          <label className="form-label" htmlFor="operator-password">
            Password
          </label>
          <input
            id="operator-password"
            className="form-control"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            required
          />
        </div>
        <button className="btn btn-accent w-100" type="submit" disabled={submitting}>
          {submitting ? "Signing in…" : "Sign in to Control Plane"}
        </button>
        <div className="border-top mt-4 pt-3 d-flex justify-content-between align-items-center small">
          <span className="text-secondary">Looking for your workspace?</span>
          <Link className="btn btn-outline-secondary btn-sm" to="/login">Client sign in</Link>
        </div>
      </form>
    </main>
  );
}
