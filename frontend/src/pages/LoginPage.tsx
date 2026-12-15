import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate, useSearchParams } from "react-router-dom";
import { fetchBranding, MfaRequiredError } from "../api";
import type { InstanceBranding } from "../api";
import { useAuth } from "../auth";
import { applyBrandingToDocument, defaultBranding } from "../branding";

const proofsStarted = new Set<string>();

export function LoginPage() {
  const { status, user, login, verifyMfa, acceptProof } = useAuth();
  const [params] = useSearchParams();
  const [instanceSlug, setInstanceSlug] = useState("abc");
  const [username, setUsername] = useState("admin");
  const [password, setPassword] = useState("");
  const [mfaCode, setMfaCode] = useState("");
  const [mfaPending, setMfaPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [provider, setProvider] = useState<string | null>(null);
  const [branding, setBranding] = useState<InstanceBranding>(() => defaultBranding());

  async function lookupProvider(slug: string) {
    const instance = slug.trim();
    if (instance === "") {
      setProvider(null);
      return;
    }
    try {
      const response = await fetch(`/api/auth/sign-on?instance=${encodeURIComponent(instance)}`);
      if (!response.ok) {
        setProvider(null);
        return;
      }
      const body = (await response.json()) as { enabled: boolean; address: string | null };
      const address = body.enabled ? body.address ?? "" : "";
      setProvider(address.startsWith("https://") || address.startsWith("http://") ? address : null);
    } catch {
      setProvider(null);
    }
  }

  async function lookupBranding(slug: string) {
    const instance = slug.trim();
    if (instance === "") {
      const fallback = defaultBranding();
      setBranding(fallback);
      applyBrandingToDocument(fallback);
      return;
    }
    try {
      const next = await fetchBranding(instance);
      setBranding(next);
      applyBrandingToDocument(next);
    } catch {
      const fallback = defaultBranding();
      setBranding(fallback);
      applyBrandingToDocument(fallback);
    }
  }

  useEffect(() => {
    void lookupBranding(instanceSlug);
    // Initial load for the default instance only.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const proof = params.get("proof");
  useEffect(() => {
    if (!proof || status !== "anonymous" || proofsStarted.has(proof)) {
      return;
    }
    proofsStarted.add(proof);
    const expires = Number(params.get("expires"));
    void acceptProof({
      instance: params.get("instance") ?? "",
      username: params.get("username") ?? "",
      expires,
      proof,
    }).catch((caught: unknown) => {
      setError(caught instanceof Error ? caught.message : "The sign-in proof was not accepted");
    });
  }, [acceptProof, params, proof, status]);

  if (status === "authenticated" && user) {
    return <Navigate to="/" replace />;
  }

  function isMfaRequired(caught: unknown): boolean {
    if (caught instanceof MfaRequiredError) {
      return true;
    }
    if (typeof caught === "object" && caught !== null && "mfaRequired" in caught) {
      return (caught as { mfaRequired?: boolean }).mfaRequired === true;
    }
    return caught instanceof Error && caught.name === "MfaRequiredError";
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      if (mfaPending) {
        await verifyMfa(mfaCode.trim());
        return;
      }
      await login(instanceSlug.trim(), username.trim(), password);
    } catch (caught) {
      if (isMfaRequired(caught)) {
        setMfaPending(true);
        setMfaCode("");
        setError(null);
      } else {
        setError(caught instanceof Error ? caught.message : "Invalid username or password");
      }
    } finally {
      setSubmitting(false);
    }
  }

  const logo = branding.logoText.trim() || "Nexora";
  const mark = logo.slice(0, 1).toUpperCase();

  return (
    <main className="sign-in-shell" data-login-branding="true">
      <form className="sign-in-card" onSubmit={onSubmit}>
        <div className="brand-mark" aria-hidden="true" data-login-logo-mark="true">
          {mark}
        </div>
        <h1 className="h3 mt-3 mb-1" data-login-logo-text="true">{logo}</h1>
        {branding.loginBanner.trim() ? (
          <div className="alert alert-info" role="status" data-login-banner="true">
            {branding.loginBanner}
          </div>
        ) : null}
        <p className="text-secondary mb-4">
          {mfaPending
            ? "Enter the 6-digit code from your authenticator app."
            : "Use your instance, user name, and password. If authenticator is on, the next step asks for a code."}
        </p>
        {error ? (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        ) : null}
        {!mfaPending ? (
          <>
            <div className="mb-3">
              <label className="form-label" htmlFor="instance">
                Instance
              </label>
              <input
                id="instance"
                className="form-control"
                value={instanceSlug}
                onChange={(event) => {
                  setInstanceSlug(event.target.value);
                  setProvider(null);
                }}
                onBlur={() => {
                  void lookupProvider(instanceSlug);
                  void lookupBranding(instanceSlug);
                }}
                required
              />
            </div>
            <div className="mb-3">
              <label className="form-label" htmlFor="username">
                User name
              </label>
              <input
                id="username"
                className="form-control"
                autoComplete="username"
                value={username}
                onChange={(event) => setUsername(event.target.value)}
                required
              />
            </div>
            <div className="mb-4">
              <label className="form-label" htmlFor="password">
                Password
              </label>
              <input
                id="password"
                className="form-control"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                required
              />
            </div>
            {provider ? (
              <a className="btn btn-outline-secondary w-100 mb-3" href={provider}>
                Continue at your identity provider
              </a>
            ) : null}
          </>
        ) : (
          <div className="mb-4">
            <label className="form-label" htmlFor="mfa-code">
              Authenticator code
            </label>
            <input
              id="mfa-code"
              className="form-control"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]{6}"
              maxLength={6}
              value={mfaCode}
              onChange={(event) => setMfaCode(event.target.value)}
              required
            />
          </div>
        )}
        <button className="btn btn-accent w-100" type="submit" disabled={submitting || status === "checking"}>
          {submitting ? "Logging in…" : mfaPending ? "Verify code" : "Log in"}
        </button>
        {mfaPending ? (
          <button
            className="btn btn-link w-100 mt-2"
            type="button"
            onClick={() => {
              setMfaPending(false);
              setMfaCode("");
              setError(null);
            }}
          >
            Back to password
          </button>
        ) : (
          <p className="text-secondary mt-3 mb-0">
            <Link to="/operator/login">Instance Manager</Link>
          </p>
        )}
      </form>
    </main>
  );
}
