import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate } from "react-router-dom";
import { createDevelopmentInstance, createInstance, createUatInstance, fetchInstances, fetchOperator, fetchOperatorMetrics, operatorLogout, saveModule, savePeopleLimit, saveReleaseTrack, saveRequestLimit, saveSso, saveStorageLimit } from "../api";
import type { ManagedInstance, OperatorApiMetrics, OperatorSession } from "../api";

const PRODUCTS = [
  { code: "HRSD", label: "HR Service Delivery", ready: true },
  { code: "ECENT", label: "Employee Center", ready: true },
  { code: "HRIS", label: "HRIS connectors", ready: true },
  { code: "PAYR", label: "Payroll engine", ready: true },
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

type EnvFilter = "ALL" | "PRODUCTION" | "UAT" | "DEVELOPMENT";

export function InstanceManagerPage() {
  const [session, setSession] = useState<OperatorSession | null | undefined>(undefined);
  const [instances, setInstances] = useState<ManagedInstance[]>([]);
  const [apiMetrics, setApiMetrics] = useState<OperatorApiMetrics | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [productFilter, setProductFilter] = useState("ALL");
  const [envFilter, setEnvFilter] = useState<EnvFilter>("ALL");
  const [selectedName, setSelectedName] = useState<string>("");
  const [settingsId, setSettingsId] = useState<string | null>(null);
  const [subscriptionOpen, setSubscriptionOpen] = useState(false);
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
          const first = groupCustomers(loadedInstances)[0]?.name ?? "";
          setSelectedName((currentName) => currentName || first);
        }
      })
      .catch((caught: unknown) => {
        setSession(null);
        setError(caught instanceof Error ? caught.message : "Unable to load instances");
      });
  }, []);

  async function onModule(instanceId: string, clientNameValue: string, code: string, enabled: boolean) {
    setError(null);
    try {
      const saved = await saveModule(instanceId, code, enabled);
      setInstances((current) => current.map((item) => (
        item.clientName === clientNameValue ? { ...item, products: saved.products } : item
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

  const shown = useMemo(() => customers.filter((customer) => {
    const haystack = `${customer.name} ${customer.products.join(" ")} ${customer.instances.map((instance) => `${instance.instanceName} ${instance.slug} ${instance.adminUsername}`).join(" ")}`.toLowerCase();
    if (needle && !haystack.includes(needle)) {
      return false;
    }
    if (productFilter !== "ALL" && !customer.products.includes(productFilter)) {
      return false;
    }
    if (envFilter !== "ALL" && !customer.instances.some((instance) => instance.environment === envFilter)) {
      return false;
    }
    return true;
  }), [customers, needle, productFilter, envFilter]);

  useEffect(() => {
    if (shown.length === 0) {
      return;
    }
    if (!shown.some((customer) => customer.name === selectedName)) {
      setSelectedName(shown[0].name);
      setSettingsId(null);
      setCopyFor(null);
    }
  }, [shown, selectedName]);

  const selected = shown.find((customer) => customer.name === selectedName) ?? shown[0] ?? null;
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
      setSelectedName(created.clientName);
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
    setSettingsId(instance.id);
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

  const moduleTarget = selected
    ? (selected.instances.find((instance) => instance.environment === "PRODUCTION") ?? selected.instances[0])
    : null;

  return (
    <div className="op-frame">
      <header className="sn-banner">
        <span className="sn-logo">Instance Manager</span>
        <span className="sn-workspace-label">Operator</span>
        <div className="sn-user">
          <Link className="btn btn-outline-secondary btn-sm" to="/login">Client login</Link>
          <span className="sn-avatar" aria-hidden="true">{session.displayName.slice(0, 1).toUpperCase()}</span>
          <span>{session.displayName}</span>
          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => void operatorLogout().then(() => setSession(null))}>
            Log out
          </button>
        </div>
      </header>

      <main className="op-main op-main-wide">
        <div className="op-heading">
          <div>
            <p className="eyebrow">Control plane</p>
            <h1>Organizations & instances</h1>
            <p className="text-secondary mb-0">Search and select a company, then manage subscription and environments without scrolling a long list.</p>
          </div>
          <button
            className="btn btn-accent"
            type="button"
            onClick={() => {
              setShowCreate((open) => !open);
              setError(null);
            }}
          >
            {showCreate ? "Close" : "New customer"}
          </button>
        </div>

        <div className="op-kpi-row">
          <div className="op-kpi"><strong>{customers.length}</strong><span>Customers</span></div>
          <div className="op-kpi"><strong>{productionCount}</strong><span>Production</span></div>
          <div className="op-kpi"><strong>{uatCount}</strong><span>UAT</span></div>
          <div className="op-kpi"><strong>{developmentCount}</strong><span>Development</span></div>
          {apiMetrics ? (
            <div className="op-kpi op-kpi-muted">
              <strong>{apiMetrics.requestCount}</strong>
              <span>API · {apiMetrics.failedRequests} fail · {apiMetrics.averageDurationMs} ms avg</span>
            </div>
          ) : null}
        </div>

        {error ? <div className="alert alert-danger">{error}</div> : null}

        {handoff ? (
          <section className="op-handoff" role="status">
            <div>
              <h2>{handoff.environment} ready for {handoff.clientName}</h2>
              <p>Share these once with their admin. Password is not shown again.</p>
            </div>
            <dl>
              <div><dt>Slug</dt><dd><code>{handoff.slug}</code></dd></div>
              <div><dt>Username</dt><dd><code>{handoff.username}</code></dd></div>
              <div><dt>Password</dt><dd><code>{handoff.password}</code></dd></div>
            </dl>
            <div className="op-handoff-actions">
              <button className="btn btn-accent btn-sm" type="button" onClick={() => void copy(`${handoff.slug}\n${handoff.username}\n${handoff.password}`)}>
                {copied === `${handoff.slug}\n${handoff.username}\n${handoff.password}` ? "Copied" : "Copy details"}
              </button>
              <Link className="btn btn-outline-secondary btn-sm" to="/login">Open sign-in</Link>
              <button className="btn btn-link btn-sm" type="button" onClick={() => setHandoff(null)}>Dismiss</button>
            </div>
          </section>
        ) : null}

        {showCreate ? (
          <form className="op-panel" onSubmit={onSubmit}>
            <h2>New customer</h2>
            <p className="text-secondary">Creates production and the first admin on one subscription.</p>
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
                    <small>{product.ready ? "Installable after create" : "On subscription"}</small>
                  </span>
                </label>
              ))}
            </fieldset>
            <label className={`op-check ${dedicatedDatabase ? "is-on" : ""}`}>
              <input type="checkbox" checked={dedicatedDatabase} onChange={(event) => setDedicatedDatabase(event.target.checked)} />
              <span>
                <strong>Dedicated database</strong>
                <small>Own PostgreSQL database for this company.</small>
              </span>
            </label>
            <button className="btn btn-accent" type="submit" disabled={submitting || products.length === 0}>
              {submitting ? "Creating…" : "Create production instance"}
            </button>
          </form>
        ) : null}

        {instances.length === 0 && !showCreate ? (
          <section className="op-panel">
            <h2>No customers yet</h2>
            <p className="text-secondary mb-0">Create the first company to open their production instance.</p>
          </section>
        ) : null}

        {instances.length > 0 ? (
          <div className="op-workspace">
            <aside className="op-org-list" aria-label="Organizations">
              <div className="op-org-filters">
                <input
                  className="form-control form-control-sm"
                  type="search"
                  placeholder="Search org, slug, admin…"
                  aria-label="Search organizations"
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                />
                <div className="op-filter-row">
                  <select
                    className="form-select form-select-sm"
                    aria-label="Filter by product"
                    value={productFilter}
                    onChange={(event) => setProductFilter(event.target.value)}
                  >
                    <option value="ALL">All products</option>
                    {PRODUCTS.map((product) => (
                      <option key={product.code} value={product.code}>{product.label}</option>
                    ))}
                  </select>
                  <select
                    className="form-select form-select-sm"
                    aria-label="Filter by environment"
                    value={envFilter}
                    onChange={(event) => setEnvFilter(event.target.value as EnvFilter)}
                  >
                    <option value="ALL">All envs</option>
                    <option value="PRODUCTION">Has production</option>
                    <option value="UAT">Has UAT</option>
                    <option value="DEVELOPMENT">Has development</option>
                  </select>
                </div>
                <p className="op-org-count">{shown.length} of {customers.length} organizations</p>
              </div>
              <ul className="op-org-items">
                {shown.length === 0 ? (
                  <li className="op-org-empty">No organization matches the filters.</li>
                ) : null}
                {shown.map((customer) => {
                  const active = selected?.name === customer.name;
                  const envs = customer.instances.map((instance) => instance.environment);
                  return (
                    <li key={customer.name}>
                      <button
                        type="button"
                        className={`op-org-item ${active ? "is-active" : ""}`}
                        onClick={() => {
                          setSelectedName(customer.name);
                          setSettingsId(null);
                          setCopyFor(null);
                          setSubscriptionOpen(false);
                        }}
                      >
                        <span className="op-org-avatar" aria-hidden="true">{customer.name.slice(0, 1).toUpperCase()}</span>
                        <span className="op-org-copy">
                          <strong>{customer.name}</strong>
                          <span>
                            {customer.instances.length} instance{customer.instances.length === 1 ? "" : "s"}
                            {" · "}
                            {customer.products.length} product{customer.products.length === 1 ? "" : "s"}
                          </span>
                          <span className="op-org-env-dots">
                            {(["PRODUCTION", "UAT", "DEVELOPMENT"] as const).map((env) => (
                              <span
                                key={env}
                                className={`op-env-dot ${envs.includes(env) ? "is-on" : ""}`}
                                title={environmentLabel(env)}
                              />
                            ))}
                          </span>
                        </span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            </aside>

            <section className="op-org-detail" aria-live="polite">
              {!selected ? (
                <div className="op-detail-empty">
                  <h2>Select an organization</h2>
                  <p>Choose a company on the left to manage subscription and instances.</p>
                </div>
              ) : (
                <>
                  <header className="op-detail-head">
                    <div>
                      <p className="eyebrow mb-1">Organization</p>
                      <h2>{selected.name}</h2>
                      <p className="text-secondary mb-0">
                        {selected.instances.length} environment{selected.instances.length === 1 ? "" : "s"}
                        {" · subscription shared across all copies"}
                      </p>
                    </div>
                    <div className="op-detail-actions">
                      <button
                        className={`btn btn-sm ${!subscriptionOpen ? "btn-accent" : "btn-outline-secondary"}`}
                        type="button"
                        onClick={() => setSubscriptionOpen(false)}
                      >
                        Environments ({selected.instances.length})
                      </button>
                      <button
                        className={`btn btn-sm ${subscriptionOpen ? "btn-accent" : "btn-outline-secondary"}`}
                        type="button"
                        aria-expanded={subscriptionOpen}
                        onClick={() => setSubscriptionOpen(true)}
                      >
                        Subscriptions ({selected.products.length})
                      </button>
                      {moduleTarget && moduleTarget.environment === "PRODUCTION" ? (
                        <>
                          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(moduleTarget, "uat")}>
                            Add UAT
                          </button>
                          <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(moduleTarget, "development")}>
                            Add development
                          </button>
                        </>
                      ) : null}
                    </div>
                  </header>

                  <div className="op-sub-summary">
                    {PRODUCTS.filter((product) => selected.products.includes(product.code)).map((product) => (
                      <span className="status-pill hr-state-open" key={product.code}>{product.label}</span>
                    ))}
                    {selected.products.length === 0 ? <span className="text-secondary">No products on subscription</span> : null}
                  </div>

                  {subscriptionOpen && moduleTarget ? (
                    <div className="op-sub-editor">
                      <h3>Subscription products</h3>
                      <p className="text-secondary">Toggles apply to every instance for this company.</p>
                      <div className="op-products">
                        {PRODUCTS.map((product) => {
                          const on = selected.products.includes(product.code);
                          return (
                            <label key={product.code} className={on ? "is-on" : undefined}>
                              <input
                                type="checkbox"
                                checked={on}
                                onChange={() => void onModule(moduleTarget.id, selected.name, product.code, !on)}
                              />
                              <span>
                                <strong>{product.label}</strong>
                                <small>{product.code}</small>
                              </span>
                            </label>
                          );
                        })}
                      </div>
                    </div>
                  ) : null}

                  <div className="op-instance-table-wrap">
                    <table className="op-instance-table">
                      <thead>
                        <tr>
                          <th>Environment</th>
                          <th>Instance</th>
                          <th>Slug</th>
                          <th>Admin</th>
                          <th>Track</th>
                          <th>Database</th>
                          <th />
                        </tr>
                      </thead>
                      <tbody>
                        {selected.instances.map((instance) => {
                          const open = settingsId === instance.id;
                          return (
                            <tr key={instance.id} className={open ? "is-open" : undefined}>
                              <td><span className={environmentClass(instance.environment)}>{environmentLabel(instance.environment)}</span></td>
                              <td><strong>{instance.instanceName}</strong></td>
                              <td>
                                <code>{instance.slug}</code>
                                <button className="op-inline-copy" type="button" onClick={() => void copy(instance.slug)}>
                                  {copied === instance.slug ? "Copied" : "Copy"}
                                </button>
                              </td>
                              <td><code>{instance.adminUsername}</code></td>
                              <td>{instance.releaseTrack || "STABLE"}</td>
                              <td><code>{instance.databaseName ?? "shared"}</code></td>
                              <td>
                                <button
                                  className="btn btn-outline-secondary btn-sm"
                                  type="button"
                                  aria-expanded={open}
                                  onClick={() => {
                                    setSettingsId(open ? null : instance.id);
                                    if (open) {
                                      setCopyFor(null);
                                    }
                                  }}
                                >
                                  {open ? "Close" : "Manage"}
                                </button>
                              </td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>

                  {selected.instances.map((instance) => {
                    if (settingsId !== instance.id) {
                      return null;
                    }
                    const production = instance.environment === "PRODUCTION";
                    return (
                      <div className="op-settings-panel" key={`settings-${instance.id}`}>
                        <div className="op-settings-head">
                          <h3>{instance.instanceName}</h3>
                          <span className="text-secondary">Limits, SSO, and release track for this environment only.</span>
                        </div>
                        <div className="op-settings-grid">
                          <form
                            onSubmit={(event) => {
                              event.preventDefault();
                              const data = new FormData(event.currentTarget);
                              void onReleaseTrack(instance, String(data.get("track") ?? "STABLE"));
                            }}
                          >
                            <label className="form-label" htmlFor={`track-${instance.id}`}>Release track</label>
                            <div className="op-settings-inline">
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
                              <button className="btn btn-outline-secondary btn-sm" type="submit">Save</button>
                            </div>
                          </form>
                          <form
                            onSubmit={(event) => {
                              event.preventDefault();
                              const data = new FormData(event.currentTarget);
                              void onPeopleLimit(instance, String(data.get("people") ?? ""));
                            }}
                          >
                            <label className="form-label" htmlFor={`people-${instance.id}`}>People limit</label>
                            <div className="op-settings-inline">
                              <input
                                id={`people-${instance.id}`}
                                name="people"
                                className="form-control form-control-sm"
                                type="number"
                                min={1}
                                placeholder="No limit"
                                defaultValue={instance.peopleLimit ?? ""}
                                key={`${instance.id}-people-${instance.peopleLimit ?? "none"}`}
                              />
                              <button className="btn btn-outline-secondary btn-sm" type="submit">Save</button>
                            </div>
                          </form>
                          <form
                            onSubmit={(event) => {
                              event.preventDefault();
                              const data = new FormData(event.currentTarget);
                              void onRequestLimit(instance, String(data.get("requests") ?? ""));
                            }}
                          >
                            <label className="form-label" htmlFor={`requests-${instance.id}`}>Requests / min</label>
                            <div className="op-settings-inline">
                              <input
                                id={`requests-${instance.id}`}
                                name="requests"
                                className="form-control form-control-sm"
                                type="number"
                                min={1}
                                placeholder="No limit"
                                defaultValue={instance.requestsPerMinute ?? ""}
                                key={`${instance.id}-req-${instance.requestsPerMinute ?? "none"}`}
                              />
                              <button className="btn btn-outline-secondary btn-sm" type="submit">Save</button>
                            </div>
                          </form>
                          <form
                            onSubmit={(event) => {
                              event.preventDefault();
                              const data = new FormData(event.currentTarget);
                              void onStorageLimit(instance, String(data.get("storage") ?? ""));
                            }}
                          >
                            <label className="form-label" htmlFor={`storage-${instance.id}`}>Storage MB</label>
                            <div className="op-settings-inline">
                              <input
                                id={`storage-${instance.id}`}
                                name="storage"
                                className="form-control form-control-sm"
                                type="number"
                                min={1}
                                placeholder="No limit"
                                defaultValue={instance.storageLimitMb ?? ""}
                                key={`${instance.id}-stor-${instance.storageLimitMb ?? "none"}`}
                              />
                              <button className="btn btn-outline-secondary btn-sm" type="submit">Save</button>
                            </div>
                          </form>
                          <form
                            onSubmit={(event) => {
                              event.preventDefault();
                              const data = new FormData(event.currentTarget);
                              void onSso(instance, data.get("sso") === "on");
                            }}
                          >
                            <label className="form-label" htmlFor={`sso-${instance.id}`}>Single sign-on</label>
                            <div className="op-settings-inline">
                              <label className="op-inline-check">
                                <input
                                  id={`sso-${instance.id}`}
                                  name="sso"
                                  type="checkbox"
                                  value="on"
                                  defaultChecked={instance.ssoEnabled}
                                  key={`${instance.id}-sso-${instance.ssoEnabled ? "on" : "off"}`}
                                />
                                Enabled
                              </label>
                              <button className="btn btn-outline-secondary btn-sm" type="submit">Save</button>
                            </div>
                          </form>
                        </div>
                        {production ? (
                          <div className="op-settings-actions">
                            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(instance, "uat")}>Add UAT</button>
                            <button className="btn btn-outline-secondary btn-sm" type="button" onClick={() => beginCopy(instance, "development")}>Add development</button>
                          </div>
                        ) : null}
                        {copyFor === instance.id ? (
                          <form className="op-dev-form" onSubmit={onCopy}>
                            <p>Same company and subscription. New admin for this {copyKind === "uat" ? "UAT" : "development"} copy.</p>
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
                      </div>
                    );
                  })}
                </>
              )}
            </section>
          </div>
        ) : null}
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
      const production = ordered.find((instance) => instance.environment === "PRODUCTION") ?? ordered[0];
      return { name, products: production.products, instances: ordered };
    })
    .sort((left, right) => left.name.localeCompare(right.name));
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
