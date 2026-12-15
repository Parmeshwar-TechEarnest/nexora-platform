import type { CurrentUser, InstanceBranding } from "./api";

const DEFAULT_BRANDING: InstanceBranding = {
  logoText: "Nexora",
  primaryColor: "#1d4ed8",
  loginBanner: "",
  defaultHome: "",
};

export function defaultBranding(): InstanceBranding {
  return { ...DEFAULT_BRANDING };
}

function channel(hex: string, index: number): number {
  if (hex.length === 4) {
    const digit = hex.charAt(index + 1);
    return Number.parseInt(digit + digit, 16);
  }
  const start = 1 + index * 2;
  return Number.parseInt(hex.slice(start, start + 2), 16);
}

function toHex(value: number): string {
  return Math.max(0, Math.min(255, Math.round(value))).toString(16).padStart(2, "0");
}

function mix(hex: string, factor: number, toward: number): string {
  const normalized = hex.startsWith("#") ? hex.toLowerCase() : `#${hex.toLowerCase()}`;
  const r = channel(normalized, 0);
  const g = channel(normalized, 1);
  const b = channel(normalized, 2);
  return `#${toHex(r + (toward - r) * factor)}${toHex(g + (toward - g) * factor)}${toHex(b + (toward - b) * factor)}`;
}

export function applyBrandingToDocument(branding: InstanceBranding): void {
  const color = branding.primaryColor?.trim() || DEFAULT_BRANDING.primaryColor;
  const root = document.documentElement;
  root.style.setProperty("--te-primary", color);
  root.style.setProperty("--te-primary-dark", mix(color, 0.35, 0));
  root.style.setProperty("--te-primary-light", mix(color, 0.88, 255));
  root.dataset.brandLogo = branding.logoText?.trim() || DEFAULT_BRANDING.logoText;
}

export function resolveDefaultHome(user: CurrentUser, branding: InstanceBranding | null | undefined): string {
  const configured = branding?.defaultHome?.trim() ?? "";
  if (configured !== "") {
    return configured;
  }
  const staff = user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT");
  return user.roles.includes("EMPLOYEE") && !staff ? "/portal" : "/home";
}
