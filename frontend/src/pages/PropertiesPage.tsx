import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import { fetchProperties, saveProperty } from "../api";
import type { SystemProperty } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const empty = { name: "", value: "", description: "" };

export function PropertiesPage() {
  const { user } = useAuth();
  const [properties, setProperties] = useState<SystemProperty[]>([]);
  const [draft, setDraft] = useState(empty);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    fetchProperties()
      .then(setProperties)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load properties"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = await saveProperty({
        name: draft.name.trim(),
        value: draft.value.trim(),
        description: draft.description.trim(),
      });
      setProperties((current) => [...current.filter((property) => property.name !== saved.name), saved].sort((left, right) => left.name.localeCompare(right.name)));
      setDraft(empty);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the property");
    } finally {
      setSaving(false);
    }
  }

  async function update(property: SystemProperty, value: string) {
    setError(null);
    try {
      const saved = await saveProperty({ ...property, value });
      setProperties((current) => current.map((item) => (item.name === saved.name ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the property");
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1>System properties</h1>
        </div>
        <p className="hr-banner-note">Values for this instance. An update set carries them to UAT and production. Mail uses mail.from and mail.enabled. E-sign uses esign.provider (Stub or DocuSign) plus esign.docusign.* for the DocuSign adapter shell. Outbound addresses are managed under Outbound Integration.</p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <section className="panel">
        <ul className="hr-cases">
          {properties.map((property) => (
            <li key={property.name}>
              <div className="op-instance">
                <div>
                  <strong>{property.name}</strong>
                  <span className="hr-case-for">{property.description}</span>
                </div>
                <input
                  className="form-control form-control-sm"
                  aria-label={`${property.name} value`}
                  defaultValue={property.value}
                  onBlur={(event) => {
                    if (event.target.value !== property.value) {
                      void update(property, event.target.value);
                    }
                  }}
                />
              </div>
            </li>
          ))}
        </ul>
      </section>
      <form className="panel" onSubmit={onSubmit}>
        <h2 className="h5">Add a property</h2>
        <div className="row g-3">
          <div className="col-md-4">
            <label className="form-label" htmlFor="property-name">Name</label>
            <input id="property-name" className="form-control" placeholder="company.motto" value={draft.name} onChange={(event) => setDraft((current) => ({ ...current, name: event.target.value }))} required />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="property-value">Value</label>
            <input id="property-value" className="form-control" value={draft.value} onChange={(event) => setDraft((current) => ({ ...current, value: event.target.value }))} required />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="property-description">Description</label>
            <input id="property-description" className="form-control" value={draft.description} onChange={(event) => setDraft((current) => ({ ...current, description: event.target.value }))} />
          </div>
        </div>
        <button className="btn btn-accent mt-3" type="submit" disabled={saving}>{saving ? "Saving…" : "Save property"}</button>
      </form>
    </AppShell>
  );
}
