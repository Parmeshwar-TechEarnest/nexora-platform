import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { createDirectoryGroup, fetchDirectoryGroups, fetchDirectoryRoles, fetchPeople, updateDirectoryGroup } from "../api";
import type { DirectoryGroup, DirectoryPerson, DirectoryRole } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

function peopleLabel(count: number): string {
  return count === 1 ? "1 person" : `${count} people`;
}

export function GroupsPage() {
  const { user } = useAuth();
  const [groups, setGroups] = useState<DirectoryGroup[]>([]);
  const [people, setPeople] = useState<DirectoryPerson[]>([]);
  const [roles, setRoles] = useState<DirectoryRole[]>([]);
  const [filter, setFilter] = useState("");
  const [mode, setMode] = useState<"closed" | "create" | "edit">("closed");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [name, setName] = useState("");
  const [members, setMembers] = useState<string[]>([]);
  const [groupRoles, setGroupRoles] = useState<string[]>([]);
  const [memberFilter, setMemberFilter] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  async function load() {
    const [loadedGroups, loadedPeople, loadedRoles] = await Promise.all([
      fetchDirectoryGroups(),
      fetchPeople(),
      fetchDirectoryRoles(),
    ]);
    setGroups(loadedGroups);
    setPeople(loadedPeople);
    setRoles(loadedRoles);
    return loadedGroups;
  }

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      return;
    }
    load().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load groups"));
  }, [user]);

  const selected = useMemo(
    () => groups.find((group) => group.id === selectedId) ?? null,
    [groups, selectedId],
  );

  const visible = useMemo(() => {
    const needle = filter.trim().toLowerCase();
    if (!needle) {
      return groups;
    }
    return groups.filter((group) => {
      const haystack = [group.name, ...group.roles, ...group.members].join(" ").toLowerCase();
      return haystack.includes(needle);
    });
  }, [filter, groups]);

  const visiblePeople = useMemo(() => {
    const needle = memberFilter.trim().toLowerCase();
    if (!needle) {
      return people;
    }
    return people.filter((person) => `${person.displayName} ${person.username} ${person.email}`.toLowerCase().includes(needle));
  }, [memberFilter, people]);

  function startCreate() {
    setMode("create");
    setSelectedId(null);
    setName("");
    setMembers([]);
    setGroupRoles([]);
    setMemberFilter("");
    setNotice(null);
    setError(null);
  }

  function openEdit(group: DirectoryGroup) {
    setMode("edit");
    setSelectedId(group.id);
    setName(group.name);
    setMembers([...group.members]);
    setGroupRoles([...group.roles]);
    setMemberFilter("");
    setNotice(null);
    setError(null);
  }

  function closeEditor() {
    setMode("closed");
    setSelectedId(null);
    setName("");
    setMembers([]);
    setGroupRoles([]);
    setMemberFilter("");
  }

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const created = await createDirectoryGroup(name.trim());
      const withMembers = members.length > 0 || groupRoles.length > 0
        ? await updateDirectoryGroup(created.id, members, groupRoles)
        : created;
      await load();
      openEdit(withMembers);
      setNotice(`Created ${withMembers.name}.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the group");
    } finally {
      setSaving(false);
    }
  }

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) {
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await updateDirectoryGroup(selected.id, members, groupRoles);
      await load();
      openEdit(updated);
      setNotice(`Saved ${updated.name}.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to update the group");
    } finally {
      setSaving(false);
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

  const editorOpen = mode !== "closed";

  return (
    <AppShell workspace="admin">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Admin Workspace</p>
          <h1 className="h2 mb-1">Groups</h1>
          <p className="text-secondary mb-0">Assign people and roles. Members inherit the roles granted to the group.</p>
        </div>
      </div>

      <div className="dir-page">
        {error ? <div className="alert alert-danger">{error}</div> : null}
        {notice ? <div className="alert alert-success">{notice}</div> : null}

        <div className="dir-toolbar">
          <input
            className="form-control dir-toolbar-search"
            type="search"
            placeholder="Filter groups"
            value={filter}
            onChange={(event) => setFilter(event.target.value)}
            aria-label="Filter groups"
          />
          <span className="dir-toolbar-meta">{visible.length} of {groups.length} groups</span>
          <div className="dir-toolbar-actions">
            <Link className="btn btn-outline-secondary btn-sm" to="/people">People</Link>
            <button className="btn btn-accent btn-sm" type="button" onClick={startCreate}>New group</button>
          </div>
        </div>

        <div className={`dir-layout ${editorOpen ? "" : "is-list-only"}`}>
          <section className="dir-panel" aria-label="Groups list">
            <div className="dir-panel-header">
              <h2>All groups</h2>
            </div>
            <div className="dir-table-wrap">
              {visible.length === 0 ? (
                <p className="dir-empty">{groups.length === 0 ? "No groups yet. Create the first group." : "No groups match this filter."}</p>
              ) : (
                <table className="dir-table">
                  <thead>
                    <tr>
                      <th>Name</th>
                      <th>Members</th>
                      <th>Roles</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visible.map((group) => (
                      <tr
                        key={group.id}
                        className={selectedId === group.id ? "is-selected" : undefined}
                        onClick={() => openEdit(group)}
                      >
                        <td>
                          <strong>{group.name}</strong>
                        </td>
                        <td className="dir-muted">{peopleLabel(group.members.length)}</td>
                        <td>
                          {group.roles.length === 0 ? (
                            <span className="dir-muted">None</span>
                          ) : (
                            <div className="dir-pill-row">
                              {group.roles.map((role) => (
                                <span key={role} className="dir-pill">{role}</span>
                              ))}
                            </div>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </section>

          {editorOpen ? (
            <section className="dir-panel" aria-label={mode === "create" ? "Create group" : "Edit group"}>
              <div className="dir-panel-header">
                <h2>{mode === "create" ? "New group" : `Edit ${selected?.name ?? "group"}`}</h2>
                <button className="btn btn-outline-secondary btn-sm" type="button" onClick={closeEditor}>Close</button>
              </div>
              <form className="dir-panel-body" onSubmit={mode === "create" ? onCreate : onSave}>
                <div className="mb-3">
                  <label className="form-label" htmlFor="group-name">Name</label>
                  <input
                    id="group-name"
                    className="form-control"
                    value={name}
                    onChange={(event) => setName(event.target.value)}
                    required
                    disabled={mode === "edit"}
                    placeholder="Service Desk"
                  />
                  {mode === "edit" ? (
                    <p className="form-text mb-0">Group name is set at create time. Change membership and roles below.</p>
                  ) : null}
                </div>

                <div className="mb-3">
                  <div className="d-flex justify-content-between align-items-center gap-2 mb-2">
                    <label className="form-label mb-0" htmlFor="group-member-filter">Members</label>
                    <span className="dir-muted">{peopleLabel(members.length)}</span>
                  </div>
                  <input
                    id="group-member-filter"
                    className="form-control form-control-sm mb-2"
                    type="search"
                    placeholder="Filter people"
                    value={memberFilter}
                    onChange={(event) => setMemberFilter(event.target.value)}
                  />
                  <div className="dir-check-grid">
                    {visiblePeople.length === 0 ? (
                      <span className="dir-muted">No people match.</span>
                    ) : (
                      visiblePeople.map((person) => (
                        <label key={person.id}>
                          <input
                            type="checkbox"
                            checked={members.includes(person.username)}
                            onChange={(event) => {
                              setMembers(event.target.checked
                                ? [...members, person.username]
                                : members.filter((username) => username !== person.username));
                            }}
                          />
                          <span>
                            <strong>{person.displayName}</strong>
                            <span className="dir-muted d-block">{person.username}</span>
                          </span>
                        </label>
                      ))
                    )}
                  </div>
                </div>

                <div className="mb-1">
                  <label className="form-label">Roles granted to members</label>
                  <div className="dir-check-grid">
                    {roles.map((role) => (
                      <label key={role.code}>
                        <input
                          type="checkbox"
                          checked={groupRoles.includes(role.code)}
                          onChange={(event) => {
                            setGroupRoles(event.target.checked
                              ? [...groupRoles, role.code]
                              : groupRoles.filter((code) => code !== role.code));
                          }}
                        />
                        <span>{role.name}</span>
                      </label>
                    ))}
                  </div>
                </div>

                <div className="dir-form-actions">
                  <button className="btn btn-accent" type="submit" disabled={saving || name.trim() === ""}>
                    {saving ? "Saving…" : mode === "create" ? "Create group" : "Save group"}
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
