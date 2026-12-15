export type Bookmark = { to: string; label: string };

function storageKey(owner: string, name: string): string {
  return `shell:${owner}:${name}`;
}

function read<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

function write(key: string, value: unknown): void {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Storage can be unavailable or full. The shell keeps working without it.
  }
}

export function loadFavorites(owner: string): Bookmark[] {
  const current = read<Bookmark[]>(storageKey(owner, "favorites"), []);
  if (current.length > 0) {
    return current;
  }
  // NAV-1: favorites moved from per-workspace keys to one key per person.
  const merged: Bookmark[] = [];
  const seen = new Set<string>();
  for (const workspace of ["work", "admin", "studio"]) {
    for (const item of read<Bookmark[]>(storageKey(`${owner}:${workspace}`, "favorites"), [])) {
      if (!seen.has(item.to)) {
        seen.add(item.to);
        merged.push(item);
      }
    }
  }
  if (merged.length > 0) {
    write(storageKey(owner, "favorites"), merged);
  }
  return merged;
}

export function saveFavorites(owner: string, favorites: Bookmark[]): void {
  write(storageKey(owner, "favorites"), favorites);
}

export function loadHistory(owner: string): Bookmark[] {
  return read<Bookmark[]>(storageKey(owner, "history"), []);
}

export function pushHistory(owner: string, visit: Bookmark): Bookmark[] {
  const next = [visit, ...loadHistory(owner).filter((item) => item.to !== visit.to)].slice(0, 15);
  write(storageKey(owner, "history"), next);
  return next;
}

export function loadCollapsed(owner: string): string[] {
  return read<string[]>(storageKey(owner, "collapsed"), []);
}

export function saveCollapsed(owner: string, collapsed: string[]): void {
  write(storageKey(owner, "collapsed"), collapsed);
}

export function loadNavigatorOpen(owner: string): boolean {
  return read<boolean>(storageKey(owner, "navigator"), true);
}

export function saveNavigatorOpen(owner: string, open: boolean): void {
  write(storageKey(owner, "navigator"), open);
}
