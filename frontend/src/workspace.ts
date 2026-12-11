export type Workspace = "work" | "admin" | "studio";

export function workspaceHome(workspace: Workspace): string {
  if (workspace === "admin") {
    return "/admin";
  }
  if (workspace === "studio") {
    return "/studio";
  }
  return "/home";
}

export function workspaceLabel(workspace: Workspace): string {
  if (workspace === "admin") {
    return "Admin Workspace";
  }
  if (workspace === "studio") {
    return "Developer Studio";
  }
  return "Work";
}
