export type CurrentUser = {
  username: string;
  displayName: string;
  role: string;
  roles: string[];
  instance: {
    name: string;
    slug: string;
  };
};

async function readError(response: Response, fallback: string): Promise<string> {
  try {
    const body = (await response.json()) as { message?: string };
    return body.message ?? fallback;
  } catch {
    return fallback;
  }
}

export async function fetchCurrentUser(): Promise<CurrentUser | null> {
  const response = await fetch("/api/auth/me", { credentials: "include" });
  if (response.status === 401) {
    return null;
  }
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to load the signed-in user"));
  }
  return (await response.json()) as CurrentUser;
}

export class MfaRequiredError extends Error {
  readonly mfaRequired = true as const;

  constructor(message = "Enter the authenticator code") {
    super(message);
    this.name = "MfaRequiredError";
    Object.setPrototypeOf(this, new.target.prototype);
  }
}

export async function login(instanceSlug: string, username: string, password: string): Promise<CurrentUser> {
  const response = await fetch("/api/auth/login", {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ instanceSlug, username, password }),
  });
  if (!response.ok) {
    let body: { message?: string; mfaRequired?: boolean } = {};
    try {
      body = (await response.json()) as { message?: string; mfaRequired?: boolean };
    } catch {
      body = {};
    }
    if (body.mfaRequired) {
      throw new MfaRequiredError(body.message ?? "Enter the authenticator code");
    }
    throw new Error(body.message ?? "Invalid username or password");
  }
  return (await response.json()) as CurrentUser;
}

export async function verifyMfa(code: string): Promise<CurrentUser> {
  const response = await fetch("/api/auth/mfa/verify", {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ code }),
  });
  if (!response.ok) {
    throw new Error(await readError(response, "That authenticator code is wrong"));
  }
  return (await response.json()) as CurrentUser;
}

export type MfaStatus = {
  enabled: boolean;
  pendingSetup: boolean;
  secret?: string | null;
  otpAuthUri?: string | null;
};

export function fetchMfaStatus(): Promise<MfaStatus> {
  return request("/api/auth/mfa");
}

export function beginMfaSetup(): Promise<MfaStatus> {
  return request("/api/auth/mfa/setup", { method: "POST", body: "{}" });
}

export function confirmMfaSetup(code: string): Promise<MfaStatus> {
  return request("/api/auth/mfa/confirm", { method: "POST", body: JSON.stringify({ code }) });
}

export function disableMfa(code: string): Promise<MfaStatus> {
  return request("/api/auth/mfa/disable", { method: "POST", body: JSON.stringify({ code }) });
}

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  const response = await fetch("/api/auth/password", {
    method: "PUT",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ currentPassword, newPassword }),
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to change the password"));
  }
}

export async function acceptSignOn(body: { instance: string; username: string; expires: number; proof: string }): Promise<CurrentUser> {
  const response = await fetch("/api/auth/sign-on/return", {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(await readError(response, "The sign-in proof was not accepted"));
  }
  return (await response.json()) as CurrentUser;
}

export type FieldType = "TEXT" | "NUMBER" | "DATE" | "DATE_TIME" | "BOOLEAN" | "CHOICE" | "REFERENCE" | "JOURNAL";

export type JournalKind = "COMMENT" | "WORK_NOTE";

export type ReferenceTarget = "TABLE" | "PERSON" | "GROUP" | "TASK";

export type FieldDefinition = {
  name: string;
  label: string;
  type: FieldType;
  required: boolean;
  choices: string[];
  referenceTableId: string | null;
  referenceTableLabel: string | null;
  journalKind: JournalKind | null;
  referenceTarget: ReferenceTarget;
  inherited: boolean;
};

export type TableSummary = {
  id: string;
  label: string;
  applicationName: string;
  extendsTask: boolean;
};

export type DataTable = TableSummary & {
  name: string;
  extendsTableId: string | null;
  extendsTableLabel: string | null;
  storageName: string;
  numberPrefix: string | null;
  groups: string[];
  fields: FieldDefinition[];
};

export type FieldInput = {
  label: string;
  type: FieldType;
  required: boolean;
  choices?: string[];
  referenceTableId?: string;
  journalKind?: JournalKind;
};

export type DataRecord = {
  id: string;
  values: Record<string, string>;
  createdAt: string;
  updatedAt: string;
  createdBy?: string;
  updatedBy?: string;
  updateCount?: number;
  active?: boolean;
  workNotesVisible?: boolean;
};

export type Group = {
  id: string;
  name: string;
};

export type Assignee = {
  id: string;
  displayName: string;
  username: string;
};

export type AuditEntry = {
  fieldName: string;
  oldValue: string;
  newValue: string;
  createdAt: string;
  author: string;
  entryKind?: "CHANGE" | "COMMENT" | "WORK_NOTE" | "CREATED" | "DELETED";
};

export type AttachmentInfo = {
  id: string;
  fileName: string;
  contentType: string;
  byteSize: number;
  createdAt: string;
};

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    credentials: "include",
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...init?.headers,
    },
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Request failed"));
  }
  return (await response.json()) as T;
}

export function fetchTables(): Promise<TableSummary[]> {
  return request("/api/tables");
}

export function fetchGroups(): Promise<Group[]> {
  return request("/api/groups");
}

export function fetchAssignees(): Promise<Assignee[]> {
  return request("/api/directory/assignees");
}

export function fetchTable(tableId: string): Promise<DataTable> {
  return request(`/api/tables/${tableId}`);
}

export type AccessCondition = {
  field: string;
  operator: string;
  value: string;
};

export type AccessRule = {
  id: string;
  operation: "CREATE" | "READ" | "WRITE" | "DELETE" | "EXECUTE";
  decision: "ALLOW" | "DENY";
  subjectKind: "ROLE" | "GROUP";
  roleName: string | null;
  groupId: string | null;
  groupName: string | null;
  fieldName: string | null;
  rowCondition: "OPENED_FOR_ME" | "ASSIGNMENT_GROUP" | "PUBLISHED" | null;
  conditions: AccessCondition[];
};

export function fetchAccessRules(tableId: string): Promise<AccessRule[]> {
  return request(`/api/tables/${tableId}/access-rules`);
}

export function saveAccessRule(tableId: string, body: {
  operation: AccessRule["operation"];
  decision: AccessRule["decision"];
  subjectKind: AccessRule["subjectKind"];
  roleName?: string;
  groupId?: string;
  fieldName?: string;
  rowCondition?: AccessRule["rowCondition"];
  conditions?: AccessCondition[];
}): Promise<AccessRule> {
  return request(`/api/tables/${tableId}/access-rules`, { method: "POST", body: JSON.stringify(body) });
}

export async function deleteAccessRule(tableId: string, ruleId: string): Promise<void> {
  const response = await fetch(`/api/tables/${tableId}/access-rules/${ruleId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to delete the rule"));
  }
}

export function createTable(body: {
  applicationName: string;
  label: string;
  groupName: string;
  extendsTableId?: string;
  numberPrefix?: string;
  fields: FieldInput[];
}): Promise<DataTable> {
  return request("/api/tables", { method: "POST", body: JSON.stringify(body) });
}

export function addFields(tableId: string, fields: FieldInput[]): Promise<DataTable> {
  return request(`/api/tables/${tableId}/fields`, { method: "POST", body: JSON.stringify({ fields }) });
}

export function fetchRecords(tableId: string): Promise<DataRecord[]> {
  return request(`/api/tables/${tableId}/records`);
}

export type SearchHit = {
  tableId: string;
  tableLabel: string;
  recordId: string;
  number: string;
  shortDescription: string;
};

export function searchRecords(query: string): Promise<SearchHit[]> {
  return request(`/api/search?q=${encodeURIComponent(query)}`);
}

export function fetchRecord(tableId: string, recordId: string): Promise<DataRecord> {
  return request(`/api/tables/${tableId}/records/${recordId}`);
}

export type ImportResult = {
  rowId: string;
  status: "LOADED" | "FAILED";
  message: string;
  recordId: string | null;
};

export type ImportSet = {
  id: string;
  name: string;
  targetTableId: string;
  targetLabel: string;
  rows: Array<{ id: string; position: number; values: Record<string, string> }>;
  columns: Array<{ source: string; target: string }>;
  results: ImportResult[];
};

export function createImportSet(name: string, targetTableId: string): Promise<ImportSet> {
  return request("/api/import-sets", { method: "POST", body: JSON.stringify({ name, targetTableId }) });
}

export function stageImportRows(importSetId: string, rows: Array<Record<string, string>>): Promise<ImportSet> {
  return request(`/api/import-sets/${importSetId}/rows`, { method: "POST", body: JSON.stringify({ rows }) });
}

export function saveImportMap(importSetId: string, columns: Array<{ source: string; target: string }>): Promise<ImportSet> {
  return request(`/api/import-sets/${importSetId}/map`, { method: "PUT", body: JSON.stringify({ columns }) });
}

export function runImport(importSetId: string): Promise<ImportSet> {
  return request(`/api/import-sets/${importSetId}/run`, { method: "POST" });
}

export type FormLayout = {
  sections: Array<{ name: string; fields: string[] }>;
};

export type ListLayout = {
  columns: string[];
  sortField: string | null;
  sortDirection: "ASC" | "DESC";
  filterField: string | null;
  filterValue: string | null;
};

export type RelatedListDefinition = {
  label: string;
  relatedTableId: string;
  relatedTableLabel: string;
  referenceField: string;
};

export type RelatedRecords = {
  label: string;
  tableId: string;
  columns: Array<{ name: string; label: string }>;
  records: DataRecord[];
};

export type UiPolicyCondition = {
  field: string;
  operator: string;
  value: string;
};

export type UiPolicy = {
  id: string;
  whenField: string;
  whenValue: string;
  conditions?: UiPolicyCondition[];
  thenField: string;
  effect: "HIDE" | "REQUIRE" | "READ_ONLY";
};

export type SavedFilter = {
  id: string;
  name: string;
  conditions: Array<{ field: string; operator: string; value: string }>;
};

export function fetchSavedFilters(tableId: string): Promise<SavedFilter[]> {
  return request(`/api/tables/${tableId}/filters`);
}

export function saveListFilter(tableId: string, body: {
  name: string;
  conditions: Array<{ field: string; operator: string; value: string }>;
}): Promise<SavedFilter> {
  return request(`/api/tables/${tableId}/filters`, { method: "POST", body: JSON.stringify(body) });
}

export function renameListFilter(tableId: string, filterId: string, name: string): Promise<SavedFilter> {
  return request(`/api/tables/${tableId}/filters/${filterId}`, { method: "PUT", body: JSON.stringify({ name }) });
}

export async function deleteListFilter(tableId: string, filterId: string): Promise<void> {
  const response = await fetch(`/api/tables/${tableId}/filters/${filterId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to remove the filter"));
  }
}

export function fetchUiPolicies(tableId: string): Promise<UiPolicy[]> {
  return request(`/api/tables/${tableId}/ui-policies`);
}

export function createUiPolicy(tableId: string, body: {
  whenField?: string;
  whenValue?: string;
  conditions?: UiPolicyCondition[];
  thenField: string;
  effect: "HIDE" | "REQUIRE" | "READ_ONLY";
}): Promise<UiPolicy> {
  return request(`/api/tables/${tableId}/ui-policies`, { method: "POST", body: JSON.stringify(body) });
}

export type ClientScriptWhen = "ON_LOAD" | "ON_CHANGE" | "ON_SUBMIT";

export type ClientScript = {
  id: string;
  name: string;
  whenType: ClientScriptWhen;
  fieldName: string | null;
  script: string;
  active: boolean;
};

export function fetchClientScripts(tableId: string): Promise<ClientScript[]> {
  return request(`/api/tables/${tableId}/client-scripts`);
}

export function createClientScript(tableId: string, body: {
  name: string;
  whenType: ClientScriptWhen;
  fieldName?: string;
  script: string;
  active?: boolean;
}): Promise<ClientScript> {
  return request(`/api/tables/${tableId}/client-scripts`, { method: "POST", body: JSON.stringify(body) });
}

export function fetchForm(tableId: string): Promise<FormLayout> {
  return request(`/api/tables/${tableId}/form`);
}

export function saveForm(tableId: string, body: FormLayout): Promise<FormLayout> {
  return request(`/api/tables/${tableId}/form`, { method: "PUT", body: JSON.stringify(body) });
}

export function fetchListLayout(tableId: string): Promise<ListLayout> {
  return request(`/api/tables/${tableId}/list`);
}

export function saveListLayout(tableId: string, body: ListLayout): Promise<ListLayout> {
  return request(`/api/tables/${tableId}/list`, { method: "PUT", body: JSON.stringify(body) });
}

export function fetchRelatedLists(tableId: string): Promise<RelatedListDefinition[]> {
  return request(`/api/tables/${tableId}/related-lists`);
}

export function saveRelatedLists(tableId: string, lists: Array<{ label: string; relatedTableId: string; referenceField: string }>): Promise<RelatedListDefinition[]> {
  return request(`/api/tables/${tableId}/related-lists`, { method: "PUT", body: JSON.stringify({ lists }) });
}

export function fetchRelatedRecords(tableId: string, recordId: string): Promise<RelatedRecords[]> {
  return request(`/api/tables/${tableId}/records/${recordId}/related`);
}

export type EsignSendResult = {
  letterId: string;
  issueStatus: string;
  provider: string;
  envelopeId: string;
  outbound?: Record<string, unknown>;
};

export type EsignConfig = {
  provider: string;
  docusignAccountId: string;
  docusignBaseUrl: string;
  docusignIntegrationKeyMasked: string;
  docusignReady: boolean;
};

export function fetchEsignConfig(): Promise<EsignConfig> {
  return request("/api/esign/config");
}

export function saveEsignConfig(body: {
  provider: string;
  docusignAccountId?: string;
  docusignBaseUrl?: string;
  docusignIntegrationKey?: string;
}): Promise<EsignConfig> {
  return request("/api/esign/config", { method: "PUT", body: JSON.stringify(body) });
}

export type PayrollGenerateResult = {
  periodId: string;
  created: number;
  skipped: number;
  payslipIds: string[];
};

export function generatePayslips(periodId: string): Promise<PayrollGenerateResult> {
  return request(`/api/payroll/periods/${periodId}/generate`, { method: "POST", body: "{}" });
}

export async function exportPeriodPayslipsCsv(periodId: string): Promise<{ blob: Blob; fileName: string }> {
  const response = await fetch(`/api/payroll/periods/${periodId}/export.csv`, { credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to export payslips"));
  }
  const disposition = response.headers.get("Content-Disposition") ?? "";
  const match = /filename=\"([^\"]+)\"/.exec(disposition);
  const fileName = match?.[1] || `payslips-${periodId}.csv`;
  return { blob: await response.blob(), fileName };
}

export function sendLetterForSignature(letterId: string): Promise<EsignSendResult> {
  return request(`/api/esign/letters/${letterId}/send`, { method: "POST", body: "{}" });
}

export function completeEsignCallback(body: { envelopeId: string; status?: string }): Promise<EsignSendResult> {
  return request("/api/esign/callback", { method: "POST", body: JSON.stringify(body) });
}

export function generateDocument(tableId: string, recordId: string, templateId: string): Promise<DataRecord> {
  return request(`/api/tables/${tableId}/records/${recordId}/documents`, {
    method: "POST",
    body: JSON.stringify({ templateId }),
  });
}

export async function openLetterPrint(tableId: string, recordId: string): Promise<void> {
  const response = await fetch(`/api/tables/${tableId}/records/${recordId}/letter`, {
    method: "GET",
    credentials: "include",
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to open the letter"));
  }
  const html = await response.text();
  const blob = new Blob([html], { type: "text/html" });
  const url = URL.createObjectURL(blob);
  window.open(url, "_blank", "noopener,noreferrer");
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

export function saveRecord(tableId: string, values: Record<string, string>, recordId?: string): Promise<DataRecord> {
  const path = recordId ? `/api/tables/${tableId}/records/${recordId}` : `/api/tables/${tableId}/records`;
  return request(path, { method: recordId ? "PUT" : "POST", body: JSON.stringify({ values }) });
}

export async function deleteRecord(tableId: string, recordId: string): Promise<void> {
  const response = await fetch(`/api/tables/${tableId}/records/${recordId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to delete the record"));
  }
}

export function fetchHistory(tableId: string, recordId: string): Promise<AuditEntry[]> {
  return request(`/api/tables/${tableId}/records/${recordId}/history`);
}

export function fetchAttachments(tableId: string, recordId: string): Promise<AttachmentInfo[]> {
  return request(`/api/tables/${tableId}/records/${recordId}/attachments`);
}

export async function uploadAttachment(tableId: string, recordId: string, file: File): Promise<AttachmentInfo> {
  const body = new FormData();
  body.append("file", file);
  const response = await fetch(`/api/tables/${tableId}/records/${recordId}/attachments`, {
    method: "POST",
    credentials: "include",
    body,
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to attach the file"));
  }
  return (await response.json()) as AttachmentInfo;
}

export async function deleteAttachment(tableId: string, recordId: string, attachmentId: string): Promise<void> {
  const response = await fetch(`/api/tables/${tableId}/records/${recordId}/attachments/${attachmentId}`, {
    method: "DELETE",
    credentials: "include",
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to remove the file"));
  }
}

export type InstallableApp = {
  code: string;
  name: string;
  description: string;
  licensed: boolean;
  installable: boolean;
  installed: boolean;
  version: number;
  latestVersion: number;
};

export function fetchApplications(): Promise<InstallableApp[]> {
  return request("/api/applications");
}

export function installApplication(code: string): Promise<InstallableApp> {
  return request(`/api/applications/${code}/install`, { method: "POST" });
}

export function upgradeApplication(code: string): Promise<InstallableApp> {
  return request(`/api/applications/${code}/upgrade`, { method: "POST" });
}

export type CatalogQuestion = {
  label: string;
  type: string;
  required: boolean;
  choices: string[];
};

export type CatalogItemSummary = {
  id: string;
  name: string;
  detail: string;
  topic?: string | null;
  questions: CatalogQuestion[];
  fulfillment: string[];
};

export type ServiceCatalog = {
  id: string;
  name: string;
  applicationCode: string;
  items: CatalogItemSummary[];
};

export type CatalogSubmitResult = {
  requestId: string;
  requestNumber: string;
  fulfillment: Array<{ id: string; number: string; shortDescription: string }>;
};

export type PortalSection = {
  id: string;
  kind: string;
  title: string;
  body: string;
  sortOrder: number;
};

export type PortalPageLayout = {
  id: string;
  title: string;
  slug: string;
  navLabel: string;
  sortOrder: number;
  sections: PortalSection[];
};

export type PortalLayout = {
  pages: PortalPageLayout[];
};

export function fetchPortalLayout(): Promise<PortalLayout> {
  return request("/api/portal/layout");
}

export type JourneyAssignment = {
  field: string;
  value: string;
};

export type JourneyStep = {
  index: number;
  action: string;
  label: string;
  detail: string;
  approverField?: string;
  taskTable?: string;
  shortDescription?: string;
  assignmentGroup?: string;
  notification?: string;
  recipientField?: string;
  matchField?: string;
  matchFrom?: string;
  whenField?: string;
  whenValue?: string;
  createIfMissing?: boolean | null;
  updateExisting?: boolean | null;
  assignments?: JourneyAssignment[];
};

export type JourneyStepWrite = {
  action: string;
  approverField?: string;
  taskTable?: string;
  shortDescription?: string;
  assignmentGroup?: string;
  notification?: string;
  recipientField?: string;
  matchField?: string;
  matchFrom?: string;
  whenField?: string;
  whenValue?: string;
  createIfMissing?: boolean | null;
  updateExisting?: boolean | null;
  assignments?: JourneyAssignment[];
};

export type JourneyGraph = {
  id: string;
  name: string;
  detail: string;
  table: string;
  when: string;
  conditionField: string;
  conditionValue: string;
  applicationCode: string;
  steps: JourneyStep[];
};

export function fetchJourneys(): Promise<JourneyGraph[]> {
  return request("/api/journeys");
}

export function saveJourneySteps(journeyId: string, steps: JourneyStepWrite[]): Promise<JourneyGraph> {
  return request(`/api/journeys/${journeyId}/steps`, {
    method: "PUT",
    body: JSON.stringify({ steps }),
  });
}

export type JourneyExportResult = {
  journeyId: string;
  journeyName: string;
  stepCount: number;
  updateSetId: string;
  updateSetName: string;
  changes: Array<{ kind: string; target: string }>;
};

export function exportJourney(
  journeyId: string,
  body?: { updateSetId?: string; name?: string },
): Promise<JourneyExportResult> {
  return request(`/api/journeys/${journeyId}/export`, {
    method: "POST",
    body: JSON.stringify(body ?? {}),
  });
}

export type JourneyRunSummary = {
  id: string;
  recordId: string;
  recordLabel: string;
  status: string;
  nextStep: number;
  startedAt: string;
};

export type JourneyRunStepState = {
  index: number;
  action: string;
  label: string;
  state: "DONE" | "WAITING" | "ACTIVE" | "PENDING" | string;
};

export type JourneyRunOverlay = {
  id: string;
  journeyId: string;
  journeyName: string;
  recordId: string;
  recordLabel: string;
  status: string;
  nextStep: number;
  startedAt: string;
  steps: JourneyRunStepState[];
};

export function fetchJourneyRuns(journeyId: string): Promise<JourneyRunSummary[]> {
  return request(`/api/journeys/${journeyId}/runs`);
}

export function fetchJourneyRunOverlay(runId: string): Promise<JourneyRunOverlay> {
  return request(`/api/journeys/runs/${runId}`);
}

export function fetchCatalogs(): Promise<ServiceCatalog[]> {
  return request("/api/catalogs");
}

export function submitCatalogItem(itemId: string, answers: Record<string, string>, comment: string): Promise<CatalogSubmitResult> {
  return request(`/api/catalogs/items/${itemId}/submit`, {
    method: "POST",
    body: JSON.stringify({ answers, comment }),
  });
}

export type Approval = {
  id: string;
  flowName: string;
  tableId: string;
  recordId: string;
  username: string;
  decision: string;
  askedAt: string;
  decidedAt: string | null;
};

export type NotificationMessage = {
  id: string;
  name: string;
  subject: string;
  body: string;
  createdAt: string;
  emailedAt: string | null;
};

export type SlaClock = {
  name: string;
  startedAt: string;
  pausedAt: string | null;
  breachAt: string;
  breachedAt: string | null;
};

export function fetchApprovals(): Promise<Approval[]> {
  return request("/api/approvals");
}

export function decideApproval(approvalId: string, decision: "APPROVED" | "REJECTED"): Promise<Approval> {
  return request(`/api/approvals/${approvalId}/decide`, {
    method: "POST",
    body: JSON.stringify({ decision }),
  });
}

export function fetchNotifications(): Promise<NotificationMessage[]> {
  return request("/api/notifications");
}

export type JobRun = {
  id: string;
  name: string;
  ranAt: string;
  succeeded: boolean;
  detail: string | null;
};

export type ScheduledJob = {
  id: string;
  name: string;
  scheduleKind: "DAILY" | "EVERY_MINUTES";
  hour: number;
  minute: number;
  everyMinutes: number | null;
  action: "RECORD_RUN" | "WRITE_PROPERTY" | "HRIS_PULL";
  actionDetail: string | null;
  lastRanAt: string | null;
  lastSucceeded: boolean | null;
  failedRunCount: number;
  runs: JobRun[];
};

export function fetchJobs(): Promise<ScheduledJob[]> {
  return request("/api/jobs");
}

export function createJob(body: {
  name: string;
  scheduleKind: "DAILY" | "EVERY_MINUTES";
  hour?: number;
  minute?: number;
  everyMinutes?: number;
  action: "RECORD_RUN" | "WRITE_PROPERTY" | "HRIS_PULL";
  actionDetail?: string;
}): Promise<ScheduledJob> {
  return request("/api/jobs", { method: "POST", body: JSON.stringify(body) });
}

export type HrisPullResult = {
  syncRunId: string;
  status: string;
  created: number;
  updated: number;
  conflicts: number;
  detail: string;
};

export function pullHrisConnector(connectorId: string): Promise<HrisPullResult> {
  return request(`/api/hris/connectors/${connectorId}/pull`, { method: "POST", body: "{}" });
}

export type HrisAdapterInfo = {
  code: string;
  authFields: string[];
  samplePayload: Record<string, unknown>;
};

export function fetchHrisAdapters(): Promise<HrisAdapterInfo[]> {
  return request("/api/hris/adapters");
}

export type HrisConflict = {
  id: string;
  connectorId: string | null;
  externalId: string;
  field: string;
  incomingValue: string;
  currentValue: string;
  status: string;
  shortDescription: string;
};

export type HrisResolveResult = {
  conflictId: string;
  decision: string;
  status: string;
  detail: string;
};

export function fetchOpenHrisConflicts(): Promise<HrisConflict[]> {
  return request("/api/hris/conflicts");
}

export function resolveHrisConflict(conflictId: string, decision: "KEEP_LOCAL" | "TAKE_INBOUND"): Promise<HrisResolveResult> {
  return request(`/api/hris/conflicts/${conflictId}/resolve`, {
    method: "POST",
    body: JSON.stringify({ decision }),
  });
}

export function runJobNow(jobId: string): Promise<ScheduledJob> {
  return request(`/api/jobs/${jobId}/run`, { method: "POST", body: "{}" });
}

export function fetchClocks(tableId: string, recordId: string): Promise<SlaClock[]> {
  return request(`/api/tables/${tableId}/records/${recordId}/slas`);
}

export type OperatorSession = {
  username: string;
  displayName: string;
};

export type ManagedInstance = {
  id: string;
  clientName: string;
  instanceName: string;
  slug: string;
  adminUsername: string;
  products: string[];
  createdAt: string;
  environment: string;
  peopleLimit: number | null;
  requestsPerMinute: number | null;
  storageLimitMb: number | null;
  ssoEnabled: boolean;
  databaseName: string | null;
  releaseTrack: string;
};

export type OperatorApiMetrics = {
  requestCount: number;
  failedRequests: number;
  averageDurationMs: number;
  maxDurationMs: number;
};

export async function fetchOperator(): Promise<OperatorSession | null> {
  const response = await fetch("/api/operator/me", { credentials: "include" });
  if (response.status === 401) {
    return null;
  }
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to load the operator session"));
  }
  return (await response.json()) as OperatorSession;
}

export function fetchOperatorMetrics(): Promise<OperatorApiMetrics> {
  return request("/api/operator/metrics");
}

export async function operatorLogin(username: string, password: string): Promise<OperatorSession> {
  const response = await fetch("/api/operator/login", {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ username, password }),
  });
  if (!response.ok) {
    throw new Error(await readError(response, "Invalid username or password"));
  }
  return (await response.json()) as OperatorSession;
}

export async function operatorLogout(): Promise<void> {
  const response = await fetch("/api/operator/logout", { method: "POST", credentials: "include" });
  if (!response.ok && response.status !== 204) {
    throw new Error(await readError(response, "Unable to sign out"));
  }
}

export function fetchInstances(): Promise<ManagedInstance[]> {
  return request("/api/operator/instances");
}

export function saveModule(instanceId: string, code: string, enabled: boolean): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/module`, {
    method: "PUT",
    body: JSON.stringify({ code, enabled }),
  });
}

export function saveSso(instanceId: string, enabled: boolean): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/sso`, {
    method: "PUT",
    body: JSON.stringify({ enabled }),
  });
}

export type SignOn = {
  enabled: boolean;
  address: string | null;
  secret: string | null;
};

export function fetchSignOn(): Promise<SignOn> {
  return request("/api/sign-on");
}

export function saveSignOn(address: string): Promise<SignOn> {
  return request("/api/sign-on", { method: "PUT", body: JSON.stringify({ address }) });
}

export function saveStorageLimit(instanceId: string, storageLimitMb: number | null): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/storage-limit`, {
    method: "PUT",
    body: JSON.stringify({ storageLimitMb }),
  });
}

export function saveRequestLimit(instanceId: string, requestsPerMinute: number | null): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/request-limit`, {
    method: "PUT",
    body: JSON.stringify({ requestsPerMinute }),
  });
}

export function savePeopleLimit(instanceId: string, peopleLimit: number | null): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/people-limit`, {
    method: "PUT",
    body: JSON.stringify({ peopleLimit }),
  });
}

export function saveReleaseTrack(instanceId: string, releaseTrack: string): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/release-track`, {
    method: "PUT",
    body: JSON.stringify({ releaseTrack }),
  });
}

export type UpgradeEvent = {
  id: string;
  applicationCode: string;
  fromVersion: number;
  toVersion: number;
  releaseTrack: string;
  createdAt: string;
};

export function fetchUpgradeHistory(): Promise<UpgradeEvent[]> {
  return request("/api/applications/upgrades");
}

export function createInstance(body: {
  clientName: string;
  instanceName: string;
  adminUsername: string;
  adminPassword: string;
  adminDisplayName: string;
  products: string[];
  dedicatedDatabase?: boolean;
}): Promise<ManagedInstance> {
  return request("/api/operator/instances", { method: "POST", body: JSON.stringify(body) });
}

export function createDevelopmentInstance(
  instanceId: string,
  body: {
    instanceName: string;
    adminUsername: string;
    adminPassword: string;
    adminDisplayName: string;
  },
): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/development`, { method: "POST", body: JSON.stringify(body) });
}

export function createUatInstance(
  instanceId: string,
  body: {
    instanceName: string;
    adminUsername: string;
    adminPassword: string;
    adminDisplayName: string;
  },
): Promise<ManagedInstance> {
  return request(`/api/operator/instances/${instanceId}/uat`, { method: "POST", body: JSON.stringify(body) });
}

export type HrServiceItem = {
  code: string;
  name: string;
  description: string;
  center: string;
  restricted: boolean;
};

export type HrCaseSummary = {
  id: string;
  number: string;
  subject: string;
  state: string;
  center: string;
  serviceName: string | null;
  openedFor: string;
};

export type HrNote = {
  id: string;
  kind: string;
  body: string;
  author: string;
  createdAt: string;
};

export type HrCase = {
  id: string;
  number: string;
  subject: string;
  description: string;
  state: string;
  center: string;
  restricted: boolean;
  serviceName: string | null;
  openedFor: string;
  openedBy: string;
  createdAt: string;
  tasks: HrCase[];
  notes: HrNote[];
};

export type HrPerson = {
  username: string;
  displayName: string;
};

export function fetchHrServices(): Promise<HrServiceItem[]> {
  return request("/api/hr/services");
}

export function fetchHrCases(): Promise<HrCaseSummary[]> {
  return request("/api/hr/cases");
}

export function fetchHrCase(caseId: string): Promise<HrCase> {
  return request(`/api/hr/cases/${caseId}`);
}

export function openHrCase(body: { serviceCode: string; subject: string; description: string }): Promise<HrCase> {
  return request("/api/hr/cases", { method: "POST", body: JSON.stringify(body) });
}

export function addHrNote(caseId: string, kind: "COMMENT" | "WORK_NOTE", body: string): Promise<HrCase> {
  return request(`/api/hr/cases/${caseId}/notes`, { method: "POST", body: JSON.stringify({ kind, body }) });
}

export function updateHrCaseState(caseId: string, state: string): Promise<HrCase> {
  return request(`/api/hr/cases/${caseId}`, { method: "PUT", body: JSON.stringify({ state }) });
}

export function fetchHrPeople(): Promise<HrPerson[]> {
  return request("/api/hr/people");
}

export function startOnboarding(username: string): Promise<HrCase> {
  return request("/api/hr/onboarding", { method: "POST", body: JSON.stringify({ username }) });
}

export type DirectoryPerson = {
  id: string;
  username: string;
  displayName: string;
  email: string;
  active: boolean;
  managerId: string | null;
  managerName: string | null;
  roles: string[];
  groups: string[];
};

export type DirectoryGroup = {
  id: string;
  name: string;
  members: string[];
  roles: string[];
};

export type DirectoryRole = {
  code: string;
  name: string;
};

export type PeopleCount = {
  peopleLimit: number | null;
  peopleCount: number;
};

export function fetchPeople(): Promise<DirectoryPerson[]> {
  return request("/api/directory/people");
}

export function fetchPeopleCount(): Promise<PeopleCount> {
  return request("/api/directory/people-count");
}

export function savePerson(body: {
  displayName: string;
  email: string;
  username: string;
  password?: string;
  active: boolean;
  managerId: string | null;
  roles: string[];
}, personId?: string): Promise<DirectoryPerson> {
  const path = personId ? `/api/directory/people/${personId}` : "/api/directory/people";
  return request(path, { method: personId ? "PUT" : "POST", body: JSON.stringify(body) });
}

export function fetchDirectoryGroups(): Promise<DirectoryGroup[]> {
  return request("/api/directory/groups");
}

export function createDirectoryGroup(name: string): Promise<DirectoryGroup> {
  return request("/api/directory/groups", { method: "POST", body: JSON.stringify({ name }) });
}

export function updateDirectoryGroup(groupId: string, members: string[], roles: string[]): Promise<DirectoryGroup> {
  return request(`/api/directory/groups/${groupId}`, { method: "PUT", body: JSON.stringify({ members, roles }) });
}

export type SystemProperty = {
  name: string;
  value: string;
  description: string;
};

export function fetchProperties(): Promise<SystemProperty[]> {
  return request("/api/properties");
}

export function saveProperty(body: SystemProperty): Promise<SystemProperty> {
  return request("/api/properties", { method: "PUT", body: JSON.stringify(body) });
}

export type OutboundAddress = {
  address: string;
};

export type OutboundEndpoint = {
  id: string;
  name: string;
  address: string;
};

export type OutboundCall = {
  id: string;
  endpointId: string | null;
  endpointName: string;
  address: string;
  tableLabel: string;
  recordNumber: string;
  succeeded: boolean;
  statusCode: number | null;
  detail: string | null;
  calledAt: string;
};

export function fetchOutboundAddress(): Promise<OutboundAddress> {
  return request("/api/integration");
}

export function saveOutboundAddress(address: string): Promise<OutboundAddress> {
  return request("/api/integration", { method: "PUT", body: JSON.stringify({ address }) });
}

export function fetchOutboundEndpoints(): Promise<OutboundEndpoint[]> {
  return request("/api/integration/endpoints");
}

export function createOutboundEndpoint(body: { name: string; address: string }): Promise<OutboundEndpoint> {
  return request("/api/integration/endpoints", { method: "POST", body: JSON.stringify(body) });
}

export async function deleteOutboundEndpoint(endpointId: string): Promise<void> {
  const response = await fetch(`/api/integration/endpoints/${endpointId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to remove the endpoint"));
  }
}

export function fetchOutboundCalls(): Promise<OutboundCall[]> {
  return request("/api/integration/calls");
}

export type ReportCondition = {
  field: string;
  operator: string;
  value: string;
};

export type ReportSummary = {
  id: string;
  name: string;
  tableId: string;
  tableLabel: string;
  createdAt: string;
  conditions: ReportCondition[];
};

export type ReportRun = ReportSummary & {
  count: number;
  ranAt: string;
};

export function fetchReports(): Promise<ReportSummary[]> {
  return request("/api/reports");
}

export function createReport(body: {
  name: string;
  tableId: string;
  conditions?: ReportCondition[];
}): Promise<ReportSummary> {
  return request("/api/reports", { method: "POST", body: JSON.stringify(body) });
}

export function openReport(reportId: string): Promise<ReportRun> {
  return request(`/api/reports/${reportId}`);
}

export async function exportReportCsv(reportId: string): Promise<Blob> {
  const response = await fetch(`/api/reports/${reportId}/export.csv`, { credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to export the report"));
  }
  return response.blob();
}

export async function deleteReport(reportId: string): Promise<void> {
  const response = await fetch(`/api/reports/${reportId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok) {
    throw new Error(await readError(response, "Unable to remove the report"));
  }
}

export function fetchDirectoryRoles(): Promise<DirectoryRole[]> {
  return request("/api/directory/roles");
}

export async function logout(): Promise<void> {
  const response = await fetch("/api/auth/logout", {
    method: "POST",
    credentials: "include",
  });
  if (!response.ok && response.status !== 204) {
    throw new Error(await readError(response, "Unable to sign out"));
  }
}

export type ApiKeyRecord = {
  id: string;
  name: string;
  userId: string;
  username: string;
  displayName: string;
  tokenPrefix: string;
  token?: string | null;
  createdAt: string;
  lastUsedAt: string | null;
  revokedAt: string | null;
};

export function fetchApiKeys(): Promise<ApiKeyRecord[]> {
  return request("/api/api-keys");
}

export function createApiKey(body: { name: string; userId: string }): Promise<ApiKeyRecord> {
  return request("/api/api-keys", { method: "POST", body: JSON.stringify(body) });
}

export async function revokeApiKey(keyId: string): Promise<void> {
  const response = await fetch(`/api/api-keys/${keyId}`, { method: "DELETE", credentials: "include" });
  if (!response.ok && response.status !== 204) {
    throw new Error(await readError(response, "Unable to revoke the API key"));
  }
}
