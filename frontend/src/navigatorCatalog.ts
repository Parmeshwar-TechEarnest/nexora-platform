import type { CurrentUser, InstallableApp, TableSummary } from "./api";
import type { Workspace } from "./workspace";

export type NavigatorModule = { label: string; to: string; keywords?: string[] };
export type NavigatorSection = { name: string; modules: NavigatorModule[] };

function isAdmin(user: CurrentUser): boolean {
  return user.role === "ADMIN" || user.roles.includes("ADMIN");
}

function installedAppModules(apps: InstallableApp[]): NavigatorModule[] {
  return apps
    .filter((app) => app.installed && app.licensed && (app.code === "HRSD" || app.code === "PAYR" || app.code === "HRIS"))
    .map((app) => ({
      label: app.name,
      to: app.code === "PAYR" ? "/apps/payroll" : app.code === "HRIS" ? "/apps/hris" : "/apps/hrsd",
      keywords: [app.code, app.name],
    }));
}

function tableModules(tables: TableSummary[], pathPrefix: "/tables" | "/studio/tables"): NavigatorSection[] {
  const byApplication = new Map<string, NavigatorModule[]>();
  for (const table of tables) {
    const modules = byApplication.get(table.applicationName) ?? [];
    modules.push({
      label: table.label,
      to: `${pathPrefix}/${table.id}`,
      keywords: [table.label, table.applicationName, `${table.label}s`],
    });
    byApplication.set(table.applicationName, modules);
  }
  const result: NavigatorSection[] = [];
  for (const [name, modules] of byApplication) {
    result.push({ name, modules });
  }
  return result;
}

/** Full All-menu for the signed-in person: Work + Admin + Studio destinations they may open. */
export function buildNavigatorSections(
  workspace: Workspace,
  user: CurrentUser,
  tables: TableSummary[],
  apps: InstallableApp[],
): NavigatorSection[] {
  const admin = isAdmin(user);
  const sections: NavigatorSection[] = [];

  if (admin) {
    sections.push({
      name: "Workspaces",
      modules: [
        { label: "Work", to: "/home", keywords: ["work", "home"] },
        { label: "Admin", to: "/admin", keywords: ["admin", "workspace"] },
        { label: "Studio", to: "/studio", keywords: ["studio", "dictionary", "developer"] },
      ],
    });
  }

  sections.push({
    name: "Self-Service",
    modules: [
      { label: "Employee Center", to: "/portal", keywords: ["portal", "employee"] },
      { label: "Home", to: "/home", keywords: ["work", "home"] },
      { label: "Service Catalog", to: "/catalog", keywords: ["catalog", "request", "service catalog"] },
      { label: "Inbox", to: "/inbox", keywords: ["approvals", "notifications"] },
      { label: "Password", to: "/password", keywords: ["password"] },
      { label: "Authenticator", to: "/mfa", keywords: ["mfa", "totp"] },
      ...installedAppModules(apps),
    ],
  });

  if (admin) {
    sections.push({
      name: "Organization",
      modules: [
        { label: "People", to: "/people", keywords: ["users", "people", "directory"] },
        { label: "Groups", to: "/groups", keywords: ["groups"] },
      ],
    });
    sections.push({
      name: "Admin Workspace",
      modules: [
        { label: "Overview", to: "/admin", keywords: ["admin", "install"] },
        { label: "Install applications", to: "/admin", keywords: ["applications", "packages"] },
        { label: "Branding", to: "/admin/branding", keywords: ["branding", "logo", "color", "banner"] },
        { label: "Portal designer", to: "/admin/portal", keywords: ["portal", "employee center"] },
        { label: "Journey designer", to: "/admin/journeys", keywords: ["journey", "lifecycle"] },
        { label: "System Properties", to: "/properties", keywords: ["properties", "settings"] },
        { label: "Single sign-on", to: "/sign-on", keywords: ["sso", "sign-on"] },
        { label: "Scheduled Jobs", to: "/jobs", keywords: ["jobs", "schedule"] },
        { label: "Outbound Integration", to: "/integration", keywords: ["integration", "outbound"] },
        { label: "API keys", to: "/api-keys", keywords: ["api", "keys"] },
        { label: "Assignment & Routing", to: "/assignment-rules", keywords: ["assignment", "routing", "round robin", "skill"] },
        { label: "ATF Test Suites", to: "/atf", keywords: ["atf", "test", "suite", "automated"] },
        { label: "Attendance & Leave", to: "/attendance", keywords: ["attendance", "check in", "leave", "regularization"] },
        { label: "Global Search", to: "/global-search", keywords: ["search", "global", "find"] },
        { label: "GRC", to: "/grc", keywords: ["grc", "risk", "compliance", "policy", "audit"] },
        { label: "ITAM", to: "/itam", keywords: ["itam", "asset", "hardware", "software", "license"] },
        { label: "ITOM", to: "/itom", keywords: ["itom", "event", "alert", "operations"] },
        { label: "ITSM Operations", to: "/itsm", keywords: ["itsm", "change", "problem", "cab", "on-call"] },
        { label: "Business Calendars", to: "/calendars", keywords: ["calendar", "sla", "holidays", "hours"] },
        { label: "CMDB", to: "/cmdb", keywords: ["cmdb", "ci", "dependency"] },
        { label: "Dashboards", to: "/dashboards", keywords: ["dashboards", "widgets", "kpi"] },
        { label: "Event Registry & Queue", to: "/events", keywords: ["events", "queue", "script action"] },
        { label: "Schema UX", to: "/schema", keywords: ["schema", "dictionary", "dependencies"] },
        { label: "Scripts", to: "/scripts", keywords: ["scripts", "gliderecord", "background"] },
        { label: "Security Depth", to: "/security", keywords: ["security", "impersonate", "acl", "debug"] },
        { label: "Transform Maps", to: "/transform-maps", keywords: ["import", "transform", "coalesce"] },
        { label: "Virtual Agent", to: "/va", keywords: ["va", "virtual agent", "chat", "bot"] },
        { label: "Visual Task Boards", to: "/vtb", keywords: ["vtb", "kanban", "board"] },
        { label: "Reports", to: "/reports", keywords: ["reports"] },
      ],
    });
    sections.push({
      name: "Dictionary",
      modules: [
        { label: "Studio home", to: "/studio", keywords: ["studio"] },
        { label: "Tables", to: "/tables", keywords: ["tables", "dictionary"] },
        { label: "Create New", to: "/tables/new", keywords: ["create", "table"] },
        { label: "Service Catalog", to: "/studio/catalog", keywords: ["catalog", "categories", "topics", "availability"] },
        { label: "Knowledge", to: "/studio/knowledge", keywords: ["knowledge", "kb", "articles", "categories"] },
        { label: "Flow builder", to: "/studio/flows", keywords: ["flow", "workflow", "approval", "notify", "subflow"] },
      ],
    });
  }

  const pathPrefix = workspace === "studio" ? "/studio/tables" : "/tables";
  for (const section of tableModules(tables, pathPrefix)) {
    sections.push(section);
  }

  return sections;
}

export function filterNavigatorSections(sections: NavigatorSection[], query: string): NavigatorSection[] {
  const needle = query.trim().toLowerCase();
  if (!needle) {
    return sections;
  }
  return sections
    .map((section) => ({
      ...section,
      modules: section.modules.filter((module) => {
        const haystack = [section.name, module.label, ...(module.keywords ?? [])].join(" ").toLowerCase();
        return haystack.includes(needle);
      }),
    }))
    .filter((section) => section.modules.length > 0);
}

/** True when Catalog, People, and an Incident table module are reachable from the All-menu. */
export function allMenuFindsCoreTargets(sections: NavigatorSection[]): {
  catalog: boolean;
  people: boolean;
  incidents: boolean;
} {
  const flat = sections.flatMap((section) => section.modules);
  return {
    catalog: flat.some((module) => module.to === "/catalog" || module.label.toLowerCase().includes("catalog")),
    people: flat.some((module) => module.to === "/people" || module.label === "People"),
    incidents: flat.some((module) => module.label === "Incident" || (module.keywords ?? []).some((word) => word.toLowerCase().includes("incident"))),
  };
}
