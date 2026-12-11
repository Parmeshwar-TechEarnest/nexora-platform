import type { DataRecord, FieldDefinition } from "./api";

export type Operator =
  | "contains"
  | "is"
  | "is not"
  | "starts with"
  | "is empty"
  | "is not empty"
  | "greater than"
  | "less than";

export type Condition = {
  id: number;
  field: string;
  operator: Operator;
  value: string;
};

export type SortState = {
  field: string | null;
  direction: "ASC" | "DESC";
};

export type CellText = (field: FieldDefinition, record: DataRecord) => string;

export function operatorsFor(field: FieldDefinition): Operator[] {
  switch (field.type) {
    case "NUMBER":
    case "DATE":
    case "DATE_TIME":
      return ["is", "is not", "greater than", "less than", "is empty", "is not empty"];
    case "CHOICE":
    case "BOOLEAN":
    case "REFERENCE":
      return ["is", "is not", "is empty", "is not empty"];
    default:
      return ["contains", "is", "is not", "starts with", "is empty", "is not empty"];
  }
}

export function needsValue(operator: Operator): boolean {
  return operator !== "is empty" && operator !== "is not empty";
}

export function describe(condition: Condition, fields: FieldDefinition[]): string {
  const label = fields.find((field) => field.name === condition.field)?.label ?? condition.field;
  return needsValue(condition.operator) ? `${label} ${condition.operator} ${condition.value}` : `${label} ${condition.operator}`;
}

function matches(condition: Condition, field: FieldDefinition, text: string): boolean {
  const left = text.trim().toLowerCase();
  const right = condition.value.trim().toLowerCase();
  switch (condition.operator) {
    case "is empty":
      return left === "";
    case "is not empty":
      return left !== "";
    case "contains":
      return left.includes(right);
    case "starts with":
      return left.startsWith(right);
    case "is":
      return sameValue(field, left, right);
    case "is not":
      return !sameValue(field, left, right);
    case "greater than":
      return compareValues(field, left, right) > 0;
    case "less than":
      return left !== "" && compareValues(field, left, right) < 0;
  }
}

function sameValue(field: FieldDefinition, left: string, right: string): boolean {
  if (field.type === "DATE_TIME" || field.type === "DATE") {
    return left.slice(0, right.length) === right;
  }
  if (field.type === "NUMBER" && left !== "" && right !== "") {
    return Number(left) === Number(right);
  }
  return left === right;
}

function compareValues(field: FieldDefinition, left: string, right: string): number {
  if (field.type === "NUMBER") {
    return Number(left) - Number(right);
  }
  if (field.type === "DATE" || field.type === "DATE_TIME") {
    return left.slice(0, right.length).localeCompare(right);
  }
  return left.localeCompare(right, undefined, { numeric: true });
}

export function filterRecords(
  records: DataRecord[],
  fields: FieldDefinition[],
  conditions: Condition[],
  search: string,
  columns: FieldDefinition[],
  cell: CellText,
): DataRecord[] {
  const needle = search.trim().toLowerCase();
  return records.filter((record) => {
    for (const condition of conditions) {
      const field = fields.find((item) => item.name === condition.field);
      if (!field || !matches(condition, field, cell(field, record))) {
        return false;
      }
    }
    if (needle === "") {
      return true;
    }
    return columns.some((field) => cell(field, record).toLowerCase().includes(needle));
  });
}

export function sortRecords(records: DataRecord[], fields: FieldDefinition[], sort: SortState, cell: CellText): DataRecord[] {
  const field = fields.find((item) => item.name === sort.field);
  if (!field) {
    return records;
  }
  const direction = sort.direction === "ASC" ? 1 : -1;
  return [...records].sort((a, b) => {
    const left = cell(field, a);
    const right = cell(field, b);
    if (left === "" && right !== "") {
      return 1;
    }
    if (right === "" && left !== "") {
      return -1;
    }
    return compareValues(field, left.toLowerCase(), right.toLowerCase()) * direction;
  });
}

function csvCell(value: string): string {
  return /[",\n]/.test(value) ? `"${value.replace(/"/g, '""')}"` : value;
}

export function toCsv(records: DataRecord[], columns: FieldDefinition[], cell: CellText): string {
  const header = columns.map((field) => csvCell(field.label)).join(",");
  const rows = records.map((record) => columns.map((field) => csvCell(cell(field, record))).join(","));
  return [header, ...rows].join("\r\n");
}
