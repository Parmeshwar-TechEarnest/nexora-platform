import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Navigate } from "react-router-dom";
import { createApiKey, fetchApiKeys, fetchPeople, revokeApiKey } from "../api";
import type { ApiKeyRecord, DirectoryPerson } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function ApiKeysPage() {
  const { user } = useAuth();
  const [keys, setKeys] = useState<ApiKeyRecord[]>([]);
  const [people, setPeople] = useState<DirectoryPerson[]>([]);
  const [name, setName] = useState("");
  const [userId, setUserId] = useState("");
  const [createdToken, setCreatedToken] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    Promise.all([fetchApiKeys(), fetchPeople()])
      .then(([listed, directory]) => {
        setKeys(listed);
        setPeople(directory.filter((person) => person.active));
        if (!userId && directory.length > 0) {
          const admin = directory.find((person) => person.username === user.username) ?? directory[0];
          setUserId(admin.id);
        }
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load API keys"));
  }, [user]);

  if (user && user.role !== "ADMIN") {
    return <Navigate to="/home" replace />;
  }

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setCreatedToken(null);
    try {
      const created = await createApiKey({ name: name.trim(), userId });
      setKeys(await fetchApiKeys());
      setCreatedToken(created.token ?? null);
      setName("");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the API key");
    } finally {
      setSaving(false);
    }
  }

  async function onRevoke(key: ApiKeyRecord) {
    setError(null);
    try {
      await revokeApiKey(key.id);
      setKeys(await fetchApiKeys());
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to revoke the API key");
    }
  }

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2 mb-1">API keys</h1>
          <p className="text-secondary mb-0">
            Create a key for a person. Integrations send it in the <code>X-Platform-Api-Key</code> header and act as that person. The secret is shown once.
          </p>
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {createdToken ? (
        <div className="alert alert-warning">
          Copy this key now. It will not be shown again.
          <pre className="mb-0 mt-2">{createdToken}</pre>
        </div>
      ) : null}
      <section className="panel mb-3">
        <h2 className="h5">Create a key</h2>
        <form className="row g-2 align-items-end" onSubmit={(event) => void onCreate(event)}>
          <div className="col-md-4">
            <label className="form-label" htmlFor="api-key-name">Name</label>
            <input id="api-key-name" className="form-control" value={name} onChange={(event) => setName(event.target.value)} required maxLength={120} />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="api-key-person">Person</label>
            <select id="api-key-person" className="form-select" value={userId} onChange={(event) => setUserId(event.target.value)} required>
              {people.map((person) => (
                <option key={person.id} value={person.id}>{person.displayName} ({person.username})</option>
              ))}
            </select>
          </div>
          <div className="col-md-4">
            <button className="btn btn-accent" type="submit" disabled={saving || !userId}>{saving ? "Creating…" : "Create key"}</button>
          </div>
        </form>
      </section>
      <section className="panel">
        <h2 className="h5">Keys on this instance</h2>
        {keys.length === 0 ? <p className="text-secondary mb-0">No API keys yet.</p> : null}
        {keys.length > 0 ? (
          <div className="table-responsive">
            <table className="table align-middle mb-0">
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Person</th>
                  <th>Prefix</th>
                  <th>Created</th>
                  <th>Last used</th>
                  <th>Status</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {keys.map((key) => (
                  <tr key={key.id}>
                    <td>{key.name}</td>
                    <td>{key.displayName} ({key.username})</td>
                    <td><code>{key.tokenPrefix}</code></td>
                    <td>{new Date(key.createdAt).toLocaleString()}</td>
                    <td>{key.lastUsedAt ? new Date(key.lastUsedAt).toLocaleString() : "—"}</td>
                    <td>{key.revokedAt ? "Revoked" : "Active"}</td>
                    <td className="text-end">
                      {!key.revokedAt ? (
                        <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => void onRevoke(key)}>Revoke</button>
                      ) : null}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>
    </AppShell>
  );
}
