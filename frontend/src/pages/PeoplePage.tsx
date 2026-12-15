import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { fetchDirectoryRoles, fetchPeople, fetchPeopleCount, savePerson } from "../api";
import type { DirectoryPerson, DirectoryRole, PeopleCount } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

const emptyForm = {
  displayName: "",
  email: "",
  username: "",
  password: "",
  active: true,
  managerId: "",
  roles: ["EMPLOYEE"] as string[],
};

function peopleLabel(count: number): string {
  return count === 1 ? "1 person" : `${count} people`;
}

export function PeoplePage() {
  const { user } = useAuth();
  const [people, setPeople] = useState<DirectoryPerson[]>([]);
  const [count, setCount] = useState<PeopleCount | null>(null);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [filter, setFilter] = useState("");
  const [mode, setMode] = useState<"closed" | "create" | "edit">("closed");
  const [editingId, setEditingId] = useState<string | undefined>(undefined);
  const [form, setForm] = useState(emptyForm);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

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

  const visible = useMemo(() => {
    const needle = filter.trim().toLowerCase();
    if (!needle) {
      return people;
    }
    return people.filter((person) => {
      const haystack = [
        person.displayName,
        person.username,
        person.email,
        person.managerName ?? "",
        ...person.roles,
        ...person.groups,
      ].join(" ").toLowerCase();
      return haystack.includes(needle);
    });
  }, [filter, people]);

  function startCreate() {
    setMode("create");
    setEditingId(undefined);
    setForm(emptyForm);
    setNotice(null);
    setError(null);
  }

  function openEdit(person: DirectoryPerson) {
    setMode("edit");
    setEditingId(person.id);
    setForm({
      displayName: person.displayName,
      email: person.email,
      username: person.username,
      password: "",
      active: person.active,
      managerId: person.managerId ?? "",
      roles: [...person.roles],
    });
    setNotice(null);
    setError(null);
  }

  function closeEditor() {
    setMode("closed");
    setEditingId(undefined);
    setForm(emptyForm);
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await savePerson(
        {
          displayName: form.displayName.trim(),
          email: form.email.trim(),
          username: form.username.trim(),
          password: form.password || undefined,
          active: form.active,
          managerId: form.managerId || null,
          roles: form.roles,
        },
        editingId,
      );
      await load();
      openEdit(saved);
      setNotice(mode === "create" ? `Created ${saved.displayName}.` : `Saved ${saved.displayName}.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the person");
    } finally {
      setSaving(false);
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

  const editorOpen = mode !== "closed";
  const capacity = count
    ? count.peopleLimit == null
      ? peopleLabel(count.peopleCount)
      : `${count.peopleCount} of ${count.peopleLimit} people`
    : null;

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2 mb-1">People</h1>
          <p className="text-secondary mb-0">
            {capacity ? `${capacity}. ` : null}
            Create users, set managers and roles, and keep accounts active or inactive.
          </p>
        </div>
      </div>

      <div className="dir-page">
        {error ? <div className="alert alert-danger">{error}</div> : null}
        {notice ? <div className="alert alert-success">{notice}</div> : null}

        <div className="dir-toolbar">
          <input
            className="form-control dir-toolbar-search"
            type="search"
            placeholder="Filter people"
            value={filter}
            onChange={(event) => setFilter(event.target.value)}
            aria-label="Filter people"
          />
          <span className="dir-toolbar-meta">{visible.length} of {people.length} shown</span>
          <div className="dir-toolbar-actions">
            <Link className="btn btn-outline-secondary btn-sm" to="/groups">Groups</Link>
            <button className="btn btn-accent btn-sm" type="button" onClick={startCreate}>New person</button>
          </div>
        </div>

        <div className={`dir-layout ${editorOpen ? "" : "is-list-only"}`}>
          <section className="dir-panel" aria-label="People list">
            <div className="dir-panel-header">
              <h2>All people</h2>
            </div>
            <div className="dir-table-wrap">
              {visible.length === 0 ? (
                <p className="dir-empty">{people.length === 0 ? "No people yet. Create the first person." : "No people match this filter."}</p>
              ) : (
                <table className="dir-table">
                  <thead>
                    <tr>
                      <th>Name</th>
                      <th>Username</th>
                      <th>Email</th>
                      <th>Manager</th>
                      <th>Roles</th>
                      <th>Groups</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visible.map((person) => (
                      <tr
                        key={person.id}
                        className={editingId === person.id ? "is-selected" : undefined}
                        onClick={() => openEdit(person)}
                      >
                        <td><strong>{person.displayName}</strong></td>
                        <td className="dir-muted">{person.username}</td>
                        <td>{person.email}</td>
                        <td className="dir-muted">{person.managerName ?? "—"}</td>
                        <td>
                          <div className="dir-pill-row">
                            {person.roles.map((role) => (
                              <span key={role} className="dir-pill">{role}</span>
                            ))}
                          </div>
                        </td>
                        <td>
                          {person.groups.length === 0 ? (
                            <span className="dir-muted">—</span>
                          ) : (
                            <div className="dir-pill-row">
                              {person.groups.map((group) => (
                                <span key={group} className="dir-pill is-muted">{group}</span>
                              ))}
                            </div>
                          )}
                        </td>
                        <td>
                          <span className={`dir-pill ${person.active ? "" : "is-danger"}`}>
                            {person.active ? "Active" : "Inactive"}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </section>

          {editorOpen ? (
            <section className="dir-panel" aria-label={mode === "create" ? "Create person" : "Edit person"}>
              <div className="dir-panel-header">
                <h2>{mode === "create" ? "New person" : "Edit person"}</h2>
                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={closeEditor}>Close</button>
              </div>
              <form className="dir-panel-body" onSubmit={onSubmit}>
                <div className="row g-3">
                  <div className="col-12">
                    <label className="form-label" htmlFor="person-name">Display name</label>
                    <input
                      id="person-name"
                      className="form-control"
                      value={form.displayName}
                      onChange={(event) => setForm({ ...form, displayName: event.target.value })}
                      required
                    />
                  </div>
                  <div className="col-12">
                    <label className="form-label" htmlFor="person-email">Email</label>
                    <input
                      id="person-email"
                      className="form-control"
                      type="email"
                      value={form.email}
                      onChange={(event) => setForm({ ...form, email: event.target.value })}
                      required
                    />
                  </div>
                  <div className="col-12">
                    <label className="form-label" htmlFor="person-username">Username</label>
                    <input
                      id="person-username"
                      className="form-control"
                      value={form.username}
                      onChange={(event) => setForm({ ...form, username: event.target.value })}
                      required
                      disabled={mode === "edit"}
                    />
                    {mode === "edit" ? (
                      <p className="form-text mb-0">Username cannot change after create.</p>
                    ) : null}
                  </div>
                  <div className="col-12">
                    <label className="form-label" htmlFor="person-password">Password</label>
                    <input
                      id="person-password"
                      className="form-control"
                      type="password"
                      minLength={form.password ? 8 : undefined}
                      placeholder={mode === "edit" ? "Leave blank to keep current password" : "At least 8 characters"}
                      value={form.password}
                      onChange={(event) => setForm({ ...form, password: event.target.value })}
                      required={mode === "create"}
                    />
                  </div>
                  <div className="col-12">
                    <label className="form-label" htmlFor="person-manager">Manager</label>
                    <select
                      id="person-manager"
                      className="form-select"
                      value={form.managerId}
                      onChange={(event) => setForm({ ...form, managerId: event.target.value })}
                    >
                      <option value="">None</option>
                      {people.filter((person) => person.id !== editingId).map((person) => (
                        <option key={person.id} value={person.id}>{person.displayName}</option>
                      ))}
                    </select>
                  </div>
                  <div className="col-12">
                    <label className="form-check-label">
                      <input
                        className="form-check-input me-2"
                        type="checkbox"
                        checked={form.active}
                        onChange={(event) => setForm({ ...form, active: event.target.checked })}
                      />
                      Active account
                    </label>
                  </div>
                  <div className="col-12">
                    <label className="form-label">Roles</label>
                    <div className="dir-check-grid">
                      {roles.map((role) => (
                        <label key={role.code}>
                          <input
                            type="checkbox"
                            checked={form.roles.includes(role.code)}
                            onChange={(event) => {
                              setForm({
                                ...form,
                                roles: event.target.checked
                                  ? [...form.roles, role.code]
                                  : form.roles.filter((code) => code !== role.code),
                              });
                            }}
                          />
                          <span>{role.name}</span>
                        </label>
                      ))}
                    </div>
                  </div>
                </div>

                <div className="dir-form-actions">
                  <button
                    className="btn btn-accent"
                    type="submit"
                    disabled={saving || form.roles.length === 0}
                  >
                    {saving ? "Saving…" : mode === "create" ? "Create person" : "Save person"}
                  </button>
                  <button className="btn btn-outline-secondary" type="button" onClick={closeEditor}>Cancel</button>
                </div>
              </form>
            </section>
          ) : null}
        </div>
      </div>
    </AppShell>
  );
}
