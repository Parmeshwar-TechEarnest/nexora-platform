import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { fetchDirectoryRoles, fetchPeople, fetchPeopleCount, savePerson } from "../api";
import type { DirectoryPerson, DirectoryRole, PeopleCount } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const empty = {
  displayName: "",
  email: "",
  username: "",
  password: "",
  active: true,
  managerId: "",
  roles: ["EMPLOYEE"],
};

export function PeoplePage() {
  const { user } = useAuth();
  const [people, setPeople] = useState<DirectoryPerson[]>([]);
  const [count, setCount] = useState<PeopleCount | null>(null);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [form, setForm] = useState(empty);
  const [editing, setEditing] = useState<string | undefined>(undefined);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function load() {
    const [loadedPeople, loadedRoles, loadedCount] = await Promise.all([
      fetchPeople(),
      fetchDirectoryRoles(),
      fetchPeopleCount(),
    ]);
    setPeople(loadedPeople);
    setRoles(loadedRoles);
    setCount(loadedCount);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    load().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load people"));
  }, [user]);

  function edit(person: DirectoryPerson) {
    setEditing(person.id);
    setForm({
      displayName: person.displayName,
      email: person.email,
      username: person.username,
      password: "",
      active: person.active,
      managerId: person.managerId ?? "",
      roles: person.roles,
    });
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await savePerson(
        {
          displayName: form.displayName,
          email: form.email,
          username: form.username,
          password: form.password || undefined,
          active: form.active,
          managerId: form.managerId || null,
          roles: form.roles,
        },
        editing,
      );
      setForm(empty);
      setEditing(undefined);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the person");
    } finally {
      setSubmitting(false);
    }
  }

  if (user && user.role !== "ADMIN") {
    return (
      <AppShell workspace="admin">
        <section className="empty-panel">
          <h1 className="h5">People are managed by an admin</h1>
        </section>
      </AppShell>
    );
  }

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2">People</h1>
          {count ? (
            <p className="text-secondary mb-0">
              {count.peopleLimit == null
                ? `${count.peopleCount} people. No limit.`
                : `${count.peopleCount} of ${count.peopleLimit} people`}
            </p>
          ) : null}
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <form className="panel mb-4" onSubmit={onSubmit}>
        <h2 className="h5">{editing ? "Update person" : "New person"}</h2>
        <div className="row g-3">
          <div className="col-md-4">
            <label className="form-label" htmlFor="person-name">Name</label>
            <input id="person-name" className="form-control" value={form.displayName} onChange={(event) => setForm({ ...form, displayName: event.target.value })} required />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="person-email">Email</label>
            <input id="person-email" className="form-control" type="email" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} required />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="person-username">Username</label>
            <input id="person-username" className="form-control" value={form.username} onChange={(event) => setForm({ ...form, username: event.target.value })} required />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="person-password">Password</label>
            <input id="person-password" className="form-control" type="password" minLength={form.password ? 8 : undefined} placeholder={editing ? "Leave blank to keep the current password" : "At least 8 characters"} value={form.password} onChange={(event) => setForm({ ...form, password: event.target.value })} required={!editing} />
          </div>
          <div className="col-md-4">
            <label className="form-label" htmlFor="person-manager">Manager</label>
            <select id="person-manager" className="form-select" value={form.managerId} onChange={(event) => setForm({ ...form, managerId: event.target.value })}>
              <option value="">None</option>
              {people.filter((person) => person.id !== editing).map((person) => (
                <option key={person.id} value={person.id}>{person.displayName}</option>
              ))}
            </select>
          </div>
          <div className="col-md-4 d-flex align-items-end">
            <label className="form-check-label">
              <input className="form-check-input me-2" type="checkbox" checked={form.active} onChange={(event) => setForm({ ...form, active: event.target.checked })} />
              Active
            </label>
          </div>
        </div>
        <div className="d-flex flex-wrap gap-3 mt-3">
          {roles.map((role) => (
            <label key={role.code} className="form-check-label">
              <input
                className="form-check-input me-2"
                type="checkbox"
                checked={form.roles.includes(role.code)}
                onChange={(event) => {
                  setForm({
                    ...form,
                    roles: event.target.checked ? [...form.roles, role.code] : form.roles.filter((code) => code !== role.code),
                  });
                }}
              />
              {role.name}
            </label>
          ))}
        </div>
        <button className="btn btn-accent mt-3" type="submit" disabled={submitting || form.roles.length === 0}>
          {submitting ? "Saving…" : "Save person"}
        </button>
      </form>
      <ul className="table-list">
        {people.map((person) => (
          <li key={person.id}>
            <button className="app-card app-card-button" type="button" onClick={() => edit(person)}>
              <div>
                <strong>{person.displayName}</strong>
                <p className="text-secondary mb-0">{person.username} · {person.email}</p>
              </div>
              <span className="status-pill">
                {person.active ? person.roles.join(", ") : "Inactive"}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </AppShell>
  );
}
