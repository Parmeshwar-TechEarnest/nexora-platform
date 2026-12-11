import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate } from "react-router-dom";
import { createDevelopmentInstance, createInstance, createUatInstance, fetchInstances, fetchOperator, fetchOperatorMetrics, operatorLogout, saveModule, savePeopleLimit, saveReleaseTrack, saveRequestLimit, saveSso, saveStorageLimit } from "../api";
import type { ManagedInstance, OperatorApiMetrics, OperatorSession } from "../api";

const PRODUCTS = [
  { code: "HRSD", label: "HR Service Delivery", ready: true },
  { code: "ITSM", label: "IT Service Management", ready: true },
  { code: "CMDB", label: "CMDB", ready: true },
  { code: "ITAM", label: "IT Asset Management", ready: true },
  { code: "ITOM", label: "IT Operations Management", ready: true },
  { code: "CUST", label: "Customer Service", ready: true },
  { code: "SECO", label: "Security Operations", ready: true },
  { code: "GRC", label: "GRC", ready: true },
];

type Handoff = {
  clientName: string;
  instanceName: string;
  slug: string;
  username: string;
  password: string;
  environment: string;
};

type Customer = {
  name: string;
  products: string[];
  instances: ManagedInstance[];
};

export function InstanceManagerPage() {
  const [session, setSession] = useState<OperatorSession | null | undefined>(undefined);
  const [instances, setInstances] = useState<ManagedInstance[]>([]);
  const [apiMetrics, setApiMetrics] = useState<OperatorApiMetrics | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [showCreate, setShowCreate] = useState(false);
  const [clientName, setClientName] = useState("");
  const [instanceName, setInstanceName] = useState("");
  const [adminUsername, setAdminUsername] = useState("");
  const [adminPassword, setAdminPassword] = useState("");
  const [adminDisplayName, setAdminDisplayName] = useState("");
  const [products, setProducts] = useState<string[]>(["HRSD"]);
  const [dedicatedDatabase, setDedicatedDatabase] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [copyFor, setCopyFor] = useState<string | null>(null);
  const [copyKind, setCopyKind] = useState<"development" | "uat">("development");
  const [copyName, setCopyName] = useState("");
  const [copyAdmin, setCopyAdmin] = useState("");
  const [copyPassword, setCopyPassword] = useState("");
  const [copyDisplayName, setCopyDisplayName] = useState("");
  const [creatingCopy, setCreatingCopy] = useState(false);
  const [handoff, setHandoff] = useState<Handoff | null>(null);
  const [copied, setCopied] = useState<string | null>(null);

  useEffect(() => {
    fetchOperator()
      .then(async (current) => {
        setSession(current);
        if (current) {
          const [loadedInstances, metrics] = await Promise.all([fetchInstances(), fetchOperatorMetrics()]);
          setInstances(loadedInstances);
          setApiMetrics(metrics);
        }
      })
      .catch((caught: unknown) => {
        setSession(null);
        setError(caught instanceof Error ? caught.message : "Unable to load instances");
      });
  }, []);

  async function onModule(instanceId: string, clientName: string, code: string, enabled: boolean) {
    setError(null);
    try {
      const saved = await saveModule(instanceId, code, enabled);
      setInstances((current) => current.map((item) => (
        item.clientName === clientName ? { ...item, products: saved.products } : item
      )));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the module");
    }
  }

  async function onSso(instance: ManagedInstance, enabled: boolean) {
    setError(null);
    try {
      const saved = await saveSso(instance.id, enabled);
      setInstances((current) => current.map((item) => (item.id === saved.id ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save single sign-on");
    }
  }

  async function onStorageLimit(instance: ManagedInstance, raw: string) {
    setError(null);
    const storageLimitMb = raw.trim() === "" ? null : Number(raw);
    try {
      const saved = await saveStorageLimit(instance.id, storageLimitMb);
      setInstances((current) => current.map((item) => (item.id === saved.id ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the storage limit");
    }
  }

  async function onRequestLimit(instance: ManagedInstance, raw: string) {
    setError(null);
    const requestsPerMinute = raw.trim() === "" ? null : Number(raw);
    try {
      const saved = await saveRequestLimit(instance.id, requestsPerMinute);
      setInstances((current) => current.map((item) => (item.id === saved.id ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the request limit");
    }
  }

  async function onPeopleLimit(instance: ManagedInstance, raw: string) {
    setError(null);
    const peopleLimit = raw.trim() === "" ? null : Number(raw);
    try {
      const saved = await savePeopleLimit(instance.id, peopleLimit);
      setInstances((current) => current.map((item) => (item.id === saved.id ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the people limit");
    }
  }

  async function onReleaseTrack(instance: ManagedInstance, releaseTrack: string) {
    setError(null);
    try {
      const saved = await saveReleaseTrack(instance.id, releaseTrack);
      setInstances((current) => current.map((item) => (item.id === saved.id ? saved : item)));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to save the release track");
    }
  }
  const customers = useMemo(() => groupCustomers(instances), [instances]);
  const needle = query.trim().toLowerCase();
  const shown = customers.filter((customer) =>
    `${customer.name} ${customer.products.join(" ")} ${customer.instances.map((instance) => `${instance.instanceName} ${instance.slug} ${instance.adminUsername}`).join(" ")}`
      .toLowerCase()
      .includes(needle),
  );
  const productionCount = instances.filter((instance) => instance.environment === "PRODUCTION").length;
  const uatCount = instances.filter((instance) => instance.environment === "UAT").length;
  const developmentCount = instances.filter((instance) => instance.environment === "DEVELOPMENT").length;

  if (session === undefined) {
    return <p className="page-status">Checking your session…</p>;
  }

  if (session === null) {
    return <Navigate to="/operator/login" replace />;
  }

  function toggleProduct(code: string, checked: boolean) {
    setProducts((current) => (checked ? [...current, code] : current.filter((item) => item !== code)));
  }

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const created = await createInstance({
        clientName,
        instanceName,
        adminUsername,
        adminPassword,
        adminDisplayName,
        products,
        dedicatedDatabase,
      });
      setInstances((current) => [created, ...current.filter((item) => item.id !== created.id)]);
      setHandoff({
        clientName: created.clientName,
        instanceName: created.instanceName,
        slug: created.slug,
        username: created.adminUsername,
        password: adminPassword,
        environment: "Production",
      });
      setClientName("");
      setInstanceName("");
      setAdminUsername("");
      setAdminPassword("");
      setAdminDisplayName("");
      setProducts(["HRSD"]);
      setDedicatedDatabase(false);
      setShowCreate(false);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the instance");
    } finally {
      setSubmitting(false);
    }
  }

  function beginCopy(instance: ManagedInstance, kind: "development" | "uat") {
    const base = instance.instanceName.replace(/\bproduction\b/i, "").trim();
    setCopyFor(instance.id);
    setCopyKind(kind);
    setCopyName(`${base || instance.clientName} ${kind === "uat" ? "UAT" : "Development"}`);
    setCopyAdmin("");
    setCopyPassword("");
    setCopyDisplayName("");
    setError(null);
  }

  async function onCopy(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!copyFor) {
      return;
    }
    setError(null);
    setCreatingCopy(true);
    try {
      const body = {
        instanceName: copyName,
        adminUsername: copyAdmin,
        adminPassword: copyPassword,
        adminDisplayName: copyDisplayName,
      };
      const created = copyKind === "uat"
        ? await createUatInstance(copyFor, body)
        : await createDevelopmentInstance(copyFor, body);
      setInstances((current) => [created, ...current.filter((item) => item.id !== created.id)]);
      setHandoff({
        clientName: created.clientName,
        instanceName: created.instanceName,
        slug: created.slug,
        username: created.adminUsername,
        password: copyPassword,
        environment: copyKind === "uat" ? "UAT" : "Development",
      });
      setCopyFor(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create the instance");
    } finally {
      setCreatingCopy(false);
    }
  }

  async function copy(value: string) {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(value);
    } catch {
      setCopied(null);
    }
  }

  return (
    <div className="op-frame">
      <header className="sn-banner">
        <span className="sn-logo">Instance Manager</span>
        <span className="sn-instance">Operator</span>
        <div className="sn-user">
          <span className="sn-avatar" aria-hidden="true">{session.displayName.slice(0, 1).toUpperCase()}</span>
          <span>{session.displayName}</span>
          <button className="sn-user-button" type="button" onClick={() => void operatorLogout().then(() => setSession(null))}>
            Log out
          </button>
        </div>
      </header>
      <main className="op-main">
        <div className="op-heading">
          <div>
            <p className="eyebrow">Customers</p>
            <h1>Who we host</h1>
            <p className="text-secondary mb-0">Each company gets production, a UAT rehearsal, and a development copy. All three share one subscription.</p>
          </div>
          <button className="btn btn-accent" type="button" onClick={() => { setShowCreate((open) => !open); setError(null); }}>
            {showCreate ? "Close" : "New customer"}
          </button>
        </div>
        <div className="op-stats">
          <span><strong>{customers.length}</strong> customers</span>
          <span><strong>{productionCount}</strong> production</span>
          <span><strong>{uatCount}</strong> UAT</span>
          <span><strong>{developmentCount}</strong> development</span>
        </div>
        {apiMetrics ? (
          <div className="op-stats" aria-label="API metrics since process start">
            <span><strong>{apiMetrics.requestCount}</strong> API requests</span>
            <span><strong>{apiMetrics.failedRequests}</strong> failed</span>
            <span><strong>{apiMetrics.averageDurationMs}</strong> ms avg</span>
            <span><strong>{apiMetrics.maxDurationMs}</strong> ms max</span>
          </div>
        ) : null}
        {error ? <div className="alert alert-danger">{error}</div> : null}
        {handoff ? (
          <section className="op-handoff" role="status">
            <div>
              <h2>{handoff.environment} instance is ready for {handoff.clientName}</h2>
              <p>Give these details to their admin. The password is shown only this once.</p>
            </div>
            <dl>
              <div><dt>Sign-in slug</dt><dd><code>{handoff.slug}</code></dd></div>
              <div><dt>Username</dt><dd><code>{handoff.username}</code></dd></div>
              <div><dt>Password</dt><dd><code>{handoff.password}</code></dd></div>
            </dl>
            <div className="op-handoff-actions">
              <button className="btn btn-accent btn-sm" type="button" onClick={() => void copy(`${handoff.slug}\n${handoff.username}\n${handoff.password}`)}>
                {copied === `${handoff.slug}\n${handoff.username}\n${handoff.password}` ? "Copied" : "Copy details"}
              </button>
              <Link className="btn btn-outline-secondary btn-sm" to="/login">Open company sign-in</Link>
              <button className="btn btn-link btn-sm" type="button" onClick={() => setHandoff(null)}>Dismiss</button>
            </div>
          </section>
        ) : null}
        {showCreate ? (
          <form className="op-panel" onSubmit={onSubmit}>
            <h2>New customer</h2>
            <p className="text-secondary">This opens their production instance and the first admin.</p>
            <div className="row g-3">
              <div className="col-md-6">
                <label className="form-label" htmlFor="client-name">Company</label>
                <input id="client-name" className="form-control" value={clientName} onChange={(event) => setClientName(event.target.value)} required />
              </div>
              <div className="col-md-6">
                <label className="form-label" htmlFor="instance-name">Production instance name</label>
                <input id="instance-name" className="form-control" placeholder="Harbor Production" value={instanceName} onChange={(event) => setInstanceName(event.target.value)} required />
              </div>
              <div className="col-md-4">
                <label className="form-label" htmlFor="admin-name">Admin name</label>
                <input id="admin-name" className="form-control" value={adminDisplayName} onChange={(event) => setAdminDisplayName(event.target.value)} required />
              </div>
              <div className="col-md-4">
                <label className="form-label" htmlFor="admin-username">Admin username</label>
                <input id="admin-username" className="form-control" value={adminUsername} onChange={(event) => setAdminUsername(event.target.value)} required />
              </div>
              <div className="col-md-4">
                <label className="form-label" htmlFor="admin-password">Admin password</label>
                <input id="admin-password" className="form-control" type="password" minLength={8} value={adminPassword} onChange={(event) => setAdminPassword(event.target.value)} required />
              </div>
            </div>
            <fieldset className="op-products">
              <legend>Subscription</legend>
              {PRODUCTS.map((product) => (
                <label key={product.code} className={products.includes(product.code) ? "is-on" : undefined}>
                  <input
                    type="checkbox"
                    checked={products.includes(product.code)}
                    onChange={(event) => toggleProduct(product.code, event.target.checked)}
                  />
                  <span>
                    <strong>{product.label}</strong>
                    <small>{product.ready ? "Ready for the customer to install" : "Recorded on the subscription"}</small>
                  </span>
                </label>
              ))}
            </fieldset>
            <label className={dedicatedDatabase ? "is-on" : undefined} style={{ display: "flex", gap: "0.75rem", alignItems: "flex-start", margin: "1rem 0" }}>
              <input
                type="checkbox"
                checked={dedicatedDatabase}
                onChange={(event) => setDedicatedDatabase(event.target.checked)}
              />
              <span>
                <strong>Dedicated database</strong>
                <small style={{ display: "block" }}>Stores this company&apos;s records in its own PostgreSQL database. Existing shared companies stay on the shared database.</small>
              </span>
            </label>
            <button className="btn btn-accent" type="submit" disabled={submitting || products.length === 0}>
              {submitting ? "Creating…" : "Create production instance"}
            </button>
          </form>
        ) : null}
        <div className="op-toolbar">
          <input
            className="form-control"
            type="search"
            placeholder="Search company, instance, slug, or admin"
            aria-label="Search customers"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </div>
        {instances.length === 0 ? (
          <section className="op-panel">
            <h2>No customers yet</h2>
            <p className="text-secondary mb-0">Create the first company to open their production instance.</p>
          </section>
        ) : null}
        {instances.length > 0 && shown.length === 0 ? (
          <section className="op-panel">
            <p className="text-secondary mb-0">No customer matches “{query.trim()}”.</p>
          </section>
        ) : null}
        <div className="op-customers">
          {shown.map((customer) => (
            <section className="op-customer" key={customer.name}>
              <header>
                <h2>{customer.name}</h2>
                <div className="op-pills">
                  {PRODUCTS.map((product) => {
                    const on = customer.products.includes(product.code);
                    const target = customer.instances.find((instance) => instance.environment === "PRODUCTION") ?? customer.instances[0];
                    return (
                      <button
                        className={on ? "status-pill hr-state-open" : "status-pill"}
                        key={product.code}
                        type="button"
                        onClick={() => void onModule(target.id, customer.name, product.code, !on)}
                      >
                        {product.label}
                      </button>
                    );
                  })}
                </div>
              </header>
              <ul>
                {customer.instances.map((instance) => {
                  const production = instance.environment === "PRODUCTION";
                  return (
                    <li key={instance.id}>
                      <div className="op-instance">
                        <div>
                          <span className={environmentClass(instance.environment)}>
                            {environmentLabel(instance.environment)}
                          </span>
                          <strong>{instance.instanceName}</strong>
                        </div>
                        <div className="op-signin">
                          <span>Slug</span>
                          <code>{instance.slug}</code>
                          <button type="button" onClick={() => void copy(instance.slug)}>{copied === instance.slug ? "Copied" : "Copy"}</button>
                        </div>
                        <div className="op-signin">
                          <span>Database</span>
                          <code>{instance.databaseName ?? "shared"}</code>
                        </div>
                        <form
                          className="op-signin"
                          onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            void onReleaseTrack(instance, String(data.get("track") ?? "STABLE"));
                          }}
                        >
                          <label htmlFor={`track-${instance.id}`}>Release track</label>
                          <select
                            id={`track-${instance.id}`}
                            name="track"
                            className="form-select form-select-sm"
                            defaultValue={instance.releaseTrack ?? "STABLE"}
                            key={`${instance.id}-${instance.releaseTrack ?? "STABLE"}`}
                          >
                            <option value="STABLE">STABLE</option>
                            <option value="EARLY">EARLY</option>
                          </select>
                          <button type="submit">Save</button>
                        </form>
                        <div className="op-signin">
                          <span>Admin</span>
                          <code>{instance.adminUsername}</code>
                        </div>
                        <form
                          className="op-signin"
                          onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            void onPeopleLimit(instance, String(data.get("people") ?? ""));
                          }}
                        >
                          <label htmlFor={`people-${instance.id}`}>People</label>
                          <input
                            id={`people-${instance.id}`}
                            name="people"
                            className="form-control form-control-sm"
                            type="number"
                            min={1}
                            placeholder="No limit"
                            defaultValue={instance.peopleLimit ?? ""}
                            key={`${instance.id}-${instance.peopleLimit ?? "none"}`}
                          />
                          <button type="submit">Save</button>
                        </form>
                        <form
                          className="op-signin"
                          onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            void onRequestLimit(instance, String(data.get("requests") ?? ""));
                          }}
                        >
                          <label htmlFor={`requests-${instance.id}`}>Requests</label>
                          <input
                            id={`requests-${instance.id}`}
                            name="requests"
                            className="form-control form-control-sm"
                            type="number"
                            min={1}
                            placeholder="No limit"
                            defaultValue={instance.requestsPerMinute ?? ""}
                            key={`${instance.id}-${instance.requestsPerMinute ?? "none"}`}
                          />
                          <button type="submit">Save</button>
                        </form>
                        <form
                          className="op-signin"
                          onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            void onStorageLimit(instance, String(data.get("storage") ?? ""));
                          }}
                        >
                          <label htmlFor={`storage-${instance.id}`}>Storage MB</label>
                          <input
                            id={`storage-${instance.id}`}
                            name="storage"
                            className="form-control form-control-sm"
                            type="number"
                            min={1}
                            placeholder="No limit"
                            defaultValue={instance.storageLimitMb ?? ""}
                            key={`${instance.id}-${instance.storageLimitMb ?? "none"}`}
                          />
                          <button type="submit">Save</button>
                        </form>
                        <form
                          className="op-signin"
                          onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            void onSso(instance, data.get("sso") === "on");
                          }}
                        >
                          <label htmlFor={`sso-${instance.id}`}>
                            <input
                              id={`sso-${instance.id}`}
                              name="sso"
                              type="checkbox"
                              value="on"
                              defaultChecked={instance.ssoEnabled}
                              key={`${instance.id}-${instance.ssoEnabled ? "on" : "off"}`}
                            />
                            {" "}Single sign-on
                          </label>
                          <button type="submit">Save</button>
                        </form>
                        <div className="op-instance-actions">
                          {production ? (
                            <>
                              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(instance, "uat")}>Add UAT</button>
                              <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(instance, "development")}>Add development</button>
                            </>
                          ) : null}
                        </div>
                      </div>
                      {copyFor === instance.id ? (
                        <form className="op-dev-form" onSubmit={onCopy}>
                          <p>Same company and the same subscription. Choose a new admin for this {copyKind === "uat" ? "UAT" : "development"} copy.</p>
                          <div className="row g-3">
                            <div className="col-md-6">
                              <label className="form-label" htmlFor={`copy-name-${instance.id}`}>Instance name</label>
                              <input id={`copy-name-${instance.id}`} className="form-control" value={copyName} onChange={(event) => setCopyName(event.target.value)} required />
                            </div>
                            <div className="col-md-6">
                              <label className="form-label" htmlFor={`copy-display-${instance.id}`}>Admin name</label>
                              <input id={`copy-display-${instance.id}`} className="form-control" value={copyDisplayName} onChange={(event) => setCopyDisplayName(event.target.value)} required />
                            </div>
                            <div className="col-md-6">
                              <label className="form-label" htmlFor={`copy-user-${instance.id}`}>Admin username</label>
                              <input id={`copy-user-${instance.id}`} className="form-control" value={copyAdmin} onChange={(event) => setCopyAdmin(event.target.value)} required />
                            </div>
                            <div className="col-md-6">
                              <label className="form-label" htmlFor={`copy-pass-${instance.id}`}>Admin password</label>
                              <input id={`copy-pass-${instance.id}`} className="form-control" type="password" minLength={8} value={copyPassword} onChange={(event) => setCopyPassword(event.target.value)} required />
                            </div>
                          </div>
                          <div className="op-dev-actions">
                            <button className="btn btn-accent btn-sm" type="submit" disabled={creatingCopy}>
                              {creatingCopy ? "Creating…" : copyKind === "uat" ? "Create UAT instance" : "Create development instance"}
                            </button>
                            <button className="btn btn-link btn-sm" type="button" onClick={() => setCopyFor(null)}>Cancel</button>
                          </div>
                        </form>
                      ) : null}
                    </li>
                  );
                })}
              </ul>
            </section>
          ))}
        </div>
      </main>
    </div>
  );
}

function groupCustomers(instances: ManagedInstance[]): Customer[] {
  const grouped = new Map<string, ManagedInstance[]>();
  for (const instance of instances) {
    const rows = grouped.get(instance.clientName) ?? [];
    rows.push(instance);
    grouped.set(instance.clientName, rows);
  }
  return [...grouped.entries()]
    .map(([name, rows]) => {
      const ordered = [...rows].sort((left, right) => environmentRank(left) - environmentRank(right) || right.createdAt.localeCompare(left.createdAt));
      const production = ordered.find((instance) => instance.environment !== "DEVELOPMENT");
      return { name, products: (production ?? ordered[0]).products, instances: ordered };
    })
    .sort((left, right) => {
      const leftAt = left.instances[0]?.createdAt ?? "";
      const rightAt = right.instances[0]?.createdAt ?? "";
      return rightAt.localeCompare(leftAt);
    });
}

function environmentLabel(environment: string): string {
  if (environment === "DEVELOPMENT") {
    return "Development";
  }
  if (environment === "UAT") {
    return "UAT";
  }
  return "Production";
}

function environmentClass(environment: string): string {
  if (environment === "DEVELOPMENT") {
    return "status-pill hr-state-in_progress";
  }
  if (environment === "UAT") {
    return "status-pill";
  }
  return "status-pill hr-state-open";
}

function environmentRank(instance: ManagedInstance): number {
  if (instance.environment === "UAT") {
    return 1;
  }
  if (instance.environment === "DEVELOPMENT") {
    return 2;
  }
  return 0;
}
