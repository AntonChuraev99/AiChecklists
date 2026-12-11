// Pure ranking for the ⌘K palette (DESIGN_SPEC §6.10): navigation, commands, lists and templates
// are matched on the client; tasks come from `store.searchTasks`. The last row is always
// "Ask Gisti: <query>" once something is typed.

export interface PaletteEntry {
  id: string;
  label: string;
  /** Extra words that should match (e.g. "inbox" for the Inbox entry in Hindi). */
  keywords?: string[];
}

/** 0 = no match; higher is better. Label prefix > word prefix > substring > keyword. */
export function score(entry: PaletteEntry, query: string, locale = 'en'): number {
  const q = query.trim().toLocaleLowerCase(locale);
  if (!q) return 1;
  const label = entry.label.toLocaleLowerCase(locale);
  if (label === q) return 100;
  if (label.startsWith(q)) return 80;
  if (label.split(/[\s\-–—/·]+/).some((word) => word.startsWith(q))) return 60;
  if (label.includes(q)) return 40;
  if (entry.keywords?.some((k) => k.toLocaleLowerCase(locale).startsWith(q))) return 20;
  return 0;
}

/** Matching entries best first; ties keep their given order. With no query, the first `limit`. */
export function rank<T extends PaletteEntry>(entries: T[], query: string, limit: number, locale = 'en'): T[] {
  return entries
    .map((entry, index) => ({ entry, index, s: score(entry, query, locale) }))
    .filter((x) => x.s > 0)
    .sort((a, b) => b.s - a.s || a.index - b.index)
    .slice(0, limit)
    .map((x) => x.entry);
}

/** The query sent to the store: trimmed, and nothing for one character (too broad to be useful). */
export function taskQuery(query: string): string | null {
  const q = query.trim();
  return q.length >= 2 ? q : null;
}
