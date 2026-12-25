// Plain URLSearchParams in and out, instead of TanStack's default JSON-in-the-query encoding.
// The default would rewrite `?utm_term=123` as `?utm_term=%22123%22` on the next navigation and
// hand campaign values to analytics with quotes; every value here stays a string and each route's
// `validateSearch` turns it into a typed value.

export function parsePlainSearch(searchStr: string): Record<string, string> {
  const result: Record<string, string> = {};
  for (const [key, value] of new URLSearchParams(searchStr)) result[key] = value;
  return result;
}

export function stringifyPlainSearch(search: Record<string, unknown>): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(search)) {
    if (value === undefined || value === null || value === false) continue;
    params.set(key, value === true ? '1' : String(value));
  }
  const text = params.toString();
  return text ? `?${text}` : '';
}

/** `"1"` / `"true"` → true; anything else → undefined (absent). */
export function flag(value: unknown): true | undefined {
  return value === '1' || value === 'true' || value === true ? true : undefined;
}

export function oneOf<const T extends string>(allowed: readonly T[], value: unknown): T | undefined {
  return typeof value === 'string' && (allowed as readonly string[]).includes(value) ? (value as T) : undefined;
}

/** `YYYY-MM-DD` that is a real calendar date, else undefined. */
export function isoDate(value: unknown): string | undefined {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return undefined;
  const [y, m, d] = value.split('-').map(Number) as [number, number, number];
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d ? value : undefined;
}

/** Numeric route param (`/p/12`) → positive safe integer, else null. */
export function idParam(value: string): number | null {
  if (!/^\d+$/.test(value)) return null;
  const id = Number(value);
  return Number.isSafeInteger(id) && id > 0 ? id : null;
}
