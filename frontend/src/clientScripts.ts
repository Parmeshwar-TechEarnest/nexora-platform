export type ClientScriptWhen = "ON_LOAD" | "ON_CHANGE" | "ON_SUBMIT";

export type ClientScript = {
  id: string;
  name: string;
  whenType: ClientScriptWhen;
  fieldName: string | null;
  script: string;
  active: boolean;
};

export type GFormApi = {
  getValue: (field: string) => string;
  setValue: (field: string, value: string) => void;
  setDisplay: (field: string, visible: boolean) => void;
  setMandatory: (field: string, mandatory: boolean) => void;
  setReadOnly: (field: string, readOnly: boolean) => void;
  addErrorMessage: (text: string) => void;
  clearMessages: () => void;
  isNewRecord: () => boolean;
};

type RunResult = { ok: boolean; error?: string };

export function runClientScript(
  script: ClientScript,
  g_form: GFormApi,
  control?: string,
): RunResult {
  if (!script.active) {
    return { ok: true };
  }
  try {
    const runner = new Function(
      "g_form",
      "control",
      `"use strict";\n${script.script}`,
    ) as (form: GFormApi, control?: string) => unknown;
    const result = runner(g_form, control);
    if (script.whenType === "ON_SUBMIT" && result === false) {
      return { ok: false, error: "A client script blocked the save" };
    }
    return { ok: true };
  } catch (caught) {
    const message = caught instanceof Error ? caught.message : "Client script failed";
    return { ok: false, error: `${script.name}: ${message}` };
  }
}

export function runOnLoad(scripts: ClientScript[], g_form: GFormApi): string | null {
  for (const script of scripts.filter((item) => item.whenType === "ON_LOAD")) {
    const result = runClientScript(script, g_form);
    if (!result.ok) {
      return result.error ?? "Client script failed";
    }
  }
  return null;
}

export function runOnChange(
  scripts: ClientScript[],
  fieldName: string,
  g_form: GFormApi,
): string | null {
  for (const script of scripts.filter(
    (item) => item.whenType === "ON_CHANGE" && item.fieldName === fieldName,
  )) {
    const result = runClientScript(script, g_form, fieldName);
    if (!result.ok) {
      return result.error ?? "Client script failed";
    }
  }
  return null;
}

export function runOnSubmit(scripts: ClientScript[], g_form: GFormApi): string | null {
  for (const script of scripts.filter((item) => item.whenType === "ON_SUBMIT")) {
    const result = runClientScript(script, g_form);
    if (!result.ok) {
      return result.error ?? "A client script blocked the save";
    }
  }
  return null;
}
