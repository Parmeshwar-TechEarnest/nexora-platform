import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { createDirectoryGroup, fetchDirectoryGroups, fetchDirectoryRoles, fetchPeople, updateDirectoryGroup } from "../api";
import type { DirectoryGroup, DirectoryPerson, DirectoryRole } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function GroupsPage() {
  const { user } = useAuth();
  const [groups, setGroups] = useState<DirectoryGroup[]>([]);
  const [people, setPeople] = useState<DirectoryPerson[]>([]);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [name, setName] = useState("");
  const [selected, setSelected] = useState<DirectoryGroup | null>(null);
  const [members, setMembers] = useState<string[]>([]);
  const [groupRoles, setGroupRoles] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    const [loadedGroups, loadedPeople, loadedRoles] = await Promise.all([
      fetchDirectoryGroups(),
      fetchPeople(),
      fetchDirectoryRoles(),
    ]);
    setGroups(loadedGroups);
    setPeople(loadedPeople);
    setRoles(loadedRoles);
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    load().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load groups"));
  }, [user]);

  function choose(group: DirectoryGroup) {
    setSelected(group);
    setMembers(group.members);
    setGroupRoles(group.roles);
  }

  async function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    try {
      const created = await createDirectoryGroup(name.trim());
      setName("");
      await load();
      choose(created);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the group");
    }
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) {
      return;
    }
    setError(null);
    try {
      const updated = await updateDirectoryGroup(selected.id, members, groupRoles);
      setSelected(updated);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to update the group");
    }
  }

  if (user && user.role !== "ADMIN") {
    return (
      <AppShell workspace="admin">
        <section className="empty-panel">
          <h1 className="h5">Groups are managed by an admin</h1>
        </section>
      </AppShell>
    );
  }

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2">Groups</h1>
        </div>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <form className="panel mb-4" onSubmit={create}>
        <label className="form-label" htmlFor="group-name">New group</label>
        <div className="d-flex gap-2">
          <input id="group-name" className="form-control" value={name} onChange={(event) => setName(event.target.value)} required />
          <button className="btn btn-accent" type="submit">Create</button>
        </div>
      </form>
      <ul className="table-list mb-4">
        {groups.map((group) => (
          <li key={group.id}>
            <button className="app-card app-card-button" type="button" onClick={() => choose(group)}>
              <strong>{group.name}</strong>
              <span className="status-pill">{group.members.length} people</span>
            </button>
          </li>
        ))}
      </ul>
      {selected ? (
        <form className="panel" onSubmit={save}>
          <h2 className="h5">{selected.name}</h2>
          <p className="text-secondary">People</p>
          <div className="d-flex flex-wrap gap-3 mb-3">
            {people.map((person) => (
              <label key={person.id} className="form-check-label">
                <input
                  className="form-check-input me-2"
                  type="checkbox"
                  checked={members.includes(person.username)}
                  onChange={(event) => {
                    setMembers(event.target.checked ? [...members, person.username] : members.filter((username) => username !== person.username));
                  }}
                />
                {person.displayName}
              </label>
            ))}
          </div>
          <p className="text-secondary">Roles granted to members</p>
          <div className="d-flex flex-wrap gap-3">
            {roles.map((role) => (
              <label key={role.code} className="form-check-label">
                <input
                  className="form-check-input me-2"
                  type="checkbox"
                  checked={groupRoles.includes(role.code)}
                  onChange={(event) => {
                    setGroupRoles(event.target.checked ? [...groupRoles, role.code] : groupRoles.filter((code) => code !== role.code));
                  }}
                />
                {role.name}
              </label>
            ))}
          </div>
          <button className="btn btn-accent mt-3" type="submit">Save group</button>
        </form>
      ) : null}
    </AppShell>
  );
}
