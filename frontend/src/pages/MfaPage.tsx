import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import QRCode from "qrcode";
import { beginMfaSetup, confirmMfaSetup, disableMfa, fetchMfaStatus } from "../api";
import type { MfaStatus } from "../api";
import { AppShell } from "../components/AppShell";

export function MfaPage() {
  const [status, setStatus] = useState<MfaStatus | null>(null);
  const [setup, setSetup] = useState<MfaStatus | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState<string | null>(null);
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    fetchMfaStatus()
      .then(setStatus)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load authenticator status"));
  }, []);

  useEffect(() => {
    if (!setup?.otpAuthUri) {
      setQrDataUrl(null);
      return;
    }
    let cancelled = false;
    void QRCode.toDataURL(setup.otpAuthUri, { width: 220, margin: 2, errorCorrectionLevel: "M" })
      .then((url) => {
        if (!cancelled) {
          setQrDataUrl(url);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setQrDataUrl(null);
          setError("Unable to draw the authenticator QR code");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [setup?.otpAuthUri]);

  async function onStart() {
    setBusy(true);
    setError(null);
    setMessage(null);
    setQrDataUrl(null);
    try {
      setSetup(await beginMfaSetup());
      setStatus(await fetchMfaStatus());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to start authenticator setup");
    } finally {
      setBusy(false);
    }
  }

  async function onConfirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      setStatus(await confirmMfaSetup(code.trim()));
      setSetup(null);
      setQrDataUrl(null);
      setCode("");
      setMessage("Authenticator is turned on. The next password sign-in will ask for a code.");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to confirm the authenticator");
    } finally {
      setBusy(false);
    }
  }

  async function onDisable(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      setStatus(await disableMfa(code.trim()));
      setCode("");
      setMessage("Authenticator is turned off.");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to turn off the authenticator");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Self-Service</p>
          <h1>Authenticator</h1>
        </div>
        <p className="hr-banner-note">
          Turn on a time-based authenticator app for password sign-in. API keys do not use this step.
        </p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {message ? <div className="alert alert-success">{message}</div> : null}
      <section className="panel mb-3">
        <h2 className="h5">Status</h2>
        <p className="mb-0 text-secondary">
          {status == null ? "Loading…" : status.enabled ? "Authenticator is on." : "Authenticator is off."}
        </p>
      </section>
      {status && !status.enabled ? (
        <section className="panel mb-3">
          <h2 className="h5">Turn on</h2>
          {!setup ? (
            <button className="btn btn-accent" type="button" disabled={busy} onClick={() => void onStart()}>
              {busy ? "Starting…" : "Start setup"}
            </button>
          ) : (
            <>
              <p className="text-secondary">Scan this QR with your authenticator app, then enter a code to confirm. You can also type the secret by hand.</p>
              {qrDataUrl ? (
                <p className="mb-3">
                  <img src={qrDataUrl} alt="Authenticator QR code" width={220} height={220} />
                </p>
              ) : (
                <p className="text-secondary">Preparing QR…</p>
              )}
              <p className="mb-3">
                <span className="form-label d-block">Manual secret</span>
                <code>{setup.secret}</code>
              </p>
              <form onSubmit={(event) => void onConfirm(event)}>
                <div className="mb-3">
                  <label className="form-label" htmlFor="confirm-code">Authenticator code</label>
                  <input
                    id="confirm-code"
                    className="form-control"
                    inputMode="numeric"
                    pattern="[0-9]{6}"
                    maxLength={6}
                    value={code}
                    onChange={(event) => setCode(event.target.value)}
                    required
                  />
                </div>
                <button className="btn btn-accent" type="submit" disabled={busy}>{busy ? "Confirming…" : "Confirm"}</button>
              </form>
            </>
          )}
        </section>
      ) : null}
      {status?.enabled ? (
        <section className="panel">
          <h2 className="h5">Turn off</h2>
          <form onSubmit={(event) => void onDisable(event)}>
            <div className="mb-3">
              <label className="form-label" htmlFor="disable-code">Current authenticator code</label>
              <input
                id="disable-code"
                className="form-control"
                inputMode="numeric"
                pattern="[0-9]{6}"
                maxLength={6}
                value={code}
                onChange={(event) => setCode(event.target.value)}
                required
              />
            </div>
            <button className="btn btn-outline-secondary" type="submit" disabled={busy}>{busy ? "Turning off…" : "Turn off"}</button>
          </form>
        </section>
      ) : null}
    </AppShell>
  );
}
