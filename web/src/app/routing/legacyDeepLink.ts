// Gallery deep link of the former Compose/wasm web app: `/?g=create&template=<slug>&utm_*` (task doc Phase 2,
// DESIGN_SPEC §1). It now lands on `/templates/<slug>?use=1`, keeping the campaign params.
// Same rules as the Kotlin side — parseGalleryDeepLink (main.kt of the former Compose/wasm web app) + AnalyticsUtm.from:
// `g` must be exactly "create", the slug is trimmed and non-blank, only the 5 standard utm_* keys
// survive, each trimmed, non-blank and capped at 100 chars.

export const UTM_KEYS = ['utm_source', 'utm_medium', 'utm_campaign', 'utm_term', 'utm_content'] as const;
export type UtmKey = (typeof UTM_KEYS)[number];
export type UtmParams = Partial<Record<UtmKey, string>>;

/** GA4 truncates event-param values beyond 100 chars (AnalyticsUtm.MAX_VALUE_LEN). */
export const UTM_MAX_VALUE_LEN = 100;

export interface LegacyTemplateTarget {
  slug: string;
  utm: UtmParams;
}

type SearchLike = Record<string, unknown>;

function stringParam(search: SearchLike, key: string): string | null {
  const value = search[key];
  if (typeof value === 'string') return value;
  // The router may parse a numeric-looking value into a number.
  if (typeof value === 'number' && Number.isFinite(value)) return String(value);
  return null;
}

/** Picks the whitelisted campaign params out of any search object. */
export function pickUtm(search: SearchLike): UtmParams {
  const utm: UtmParams = {};
  for (const key of UTM_KEYS) {
    const value = stringParam(search, key)?.trim();
    if (value) utm[key] = value.slice(0, UTM_MAX_VALUE_LEN);
  }
  return utm;
}

/** Returns the template target for a legacy gallery link, or null when `search` is not one. */
export function parseLegacyDeepLink(search: SearchLike): LegacyTemplateTarget | null {
  if (stringParam(search, 'g') !== 'create') return null;
  const slug = stringParam(search, 'template')?.trim();
  if (!slug) return null;
  return { slug, utm: pickUtm(search) };
}
