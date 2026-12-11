import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import { fetchSignOn, saveSignOn } from "../api";
import type { SignOn } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function SignOnPage() {
  const { user } = useAuth();
  const [signOn, setSignOn] = useState<SignOn | null>(null);
  const [address, setAddress] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchSignOn()
      .then((loaded) => {
        setSignOn(loaded);
        setAddress(loaded.address ?? "");
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load sign-on"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await saveSignOn(address.trim());
      setSignOn(saved);
      setAddress(saved.address ?? "");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the identity provider address");
    } finally {
      setSaving(false);
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>Single sign-on</h1>
        </div>
        <p className="hr-banner-note">People still sign in with a username and password. The identity provider signs the return with the secret below.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {signOn && !signOn.enabled ? (
        <section className="panel">
          <p>Single sign-on is turned off.</p>
        </section>
      ) : null}
      {signOn?.enabled ? (
        <form className="panel" onSubmit={onSubmit}>
          <label className="form-label" htmlFor="identity-provider-address">Identity provider address</label>
          <input
            id="identity-provider-address"
            className="form-control"
            value={address}
            onChange={(event) => setAddress(event.target.value)}
          />
          <button className="btn btn-accent mt-3" type="submit" disabled={saving}>{saving ? "Saving…" : "Save address"}</button>
          {signOn.secret ? (
            <p className="mt-3 mb-0">Signing secret: <code>{signOn.secret}</code></p>
          ) : null}
        </form>
      ) : null}
    </AppShell>
  );
}
