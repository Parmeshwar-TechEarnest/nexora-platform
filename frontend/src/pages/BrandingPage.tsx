import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate } from "react-router-dom";
import { fetchBranding, saveBranding } from "../api";
import type { InstanceBranding } from "../api";
import { useAuth } from "../auth";
import { applyBrandingToDocument, defaultBranding } from "../branding";
import { AppShell } from "../components/AppShell";

const HOME_OPTIONS = [
  { value: "", label: "Role default (employees → Employee Center, others → Work home)" },
  { value: "/home", label: "Work home" },
  { value: "/portal", label: "Employee Center" },
  { value: "/catalog", label: "Service Catalog" },
  { value: "/inbox", label: "Inbox" },
  { value: "/admin", label: "Admin Workspace" },
  { value: "/studio", label: "Developer Studio" },
];

export function BrandingPage() {
  const { user } = useAuth();
  const [draft, setDraft] = useState<InstanceBranding>(defaultBranding());
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    setLoading(true);
    fetchBranding()
      .then((branding) => {
        setDraft(branding);
        applyBrandingToDocument(branding);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load branding"))
      .finally(() => setLoading(false));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setSaved(null);
    try {
      const next = await saveBranding({
        logoText: draft.logoText.trim() || "Nexora",
        primaryColor: draft.primaryColor.trim(),
        loginBanner: draft.loginBanner.trim(),
        defaultHome: draft.defaultHome.trim(),
      });
      setDraft(next);
      applyBrandingToDocument(next);
      setSaved("Branding saved for this instance. Login and the Work header use these values.");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save branding");
    } finally {
      setSaving(false);
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>Instance branding</h1>
        </div>
        <p className="hr-banner-note">Logo text, primary color, login banner, and default home after sign-in. Values are system properties and move with update sets.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {saved ? <div className="alert alert-success">{saved}</div> : null}
      {loading ? <p className="page-status">Loading…</p> : (
        <form className="panel" onSubmit={onSubmit} data-branding-form="true">
          <div className="row g-3">
            <div className="col-md-6">
              <label className="form-label" htmlFor="brand-logo">Logo text</label>
              <input
                id="brand-logo"
                className="form-control"
                value={draft.logoText}
                maxLength={40}
                onChange={(event) => setDraft((current) => ({ ...current, logoText: event.target.value }))}
                required
              />
            </div>
            <div className="col-md-6">
              <label className="form-label" htmlFor="brand-color">Primary color</label>
              <div className="d-flex gap-2 align-items-center">
                <input
                  id="brand-color"
                  className="form-control form-control-color"
                  type="color"
                  value={draft.primaryColor.length === 7 ? draft.primaryColor : "#1d4ed8"}
                  onChange={(event) => setDraft((current) => ({ ...current, primaryColor: event.target.value }))}
                  aria-label="Pick primary color"
                />
                <input
                  className="form-control"
                  value={draft.primaryColor}
                  onChange={(event) => setDraft((current) => ({ ...current, primaryColor: event.target.value }))}
                  placeholder="#1d4ed8"
                  required
                />
              </div>
            </div>
            <div className="col-12">
              <label className="form-label" htmlFor="brand-banner">Login banner</label>
              <textarea
                id="brand-banner"
                className="form-control"
                rows={3}
                maxLength={240}
                value={draft.loginBanner}
                onChange={(event) => setDraft((current) => ({ ...current, loginBanner: event.target.value }))}
                placeholder="Optional message on the login page"
              />
            </div>
            <div className="col-md-8">
              <label className="form-label" htmlFor="brand-home">Default home after sign-in</label>
              <select
                id="brand-home"
                className="form-select"
                value={draft.defaultHome}
                onChange={(event) => setDraft((current) => ({ ...current, defaultHome: event.target.value }))}
              >
                {HOME_OPTIONS.map((option) => (
                  <option key={option.value || "role"} value={option.value}>{option.label}</option>
                ))}
              </select>
            </div>
          </div>
          <div className="d-flex flex-wrap gap-2 mt-4">
            <button className="btn btn-accent" type="submit" disabled={saving}>
              {saving ? "Saving…" : "Save branding"}
            </button>
            <Link className="btn btn-outline-secondary" to="/admin">Admin home</Link>
            <Link className="btn btn-outline-secondary" to="/properties">System properties</Link>
          </div>
          <div className="branding-preview mt-4" style={{ borderTop: `4px solid ${draft.primaryColor}` }}>
            <p className="eyebrow mb-1">Preview</p>
            <strong data-branding-preview-logo="true">{draft.logoText.trim() || "Nexora"}</strong>
            {draft.loginBanner.trim() ? <p className="mb-0 mt-2" data-branding-preview-banner="true">{draft.loginBanner}</p> : null}
          </div>
        </form>
      )}
    </AppShell>
  );
}
