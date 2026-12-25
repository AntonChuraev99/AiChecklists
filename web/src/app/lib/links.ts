// URL detection for the details panel's "Open link" rows (v1 ItemDetailsSheet: one row per URL
// found in the task text and note, deduplicated). Plus the fixed external URLs the app links to.

/** Legal pages live on Firebase Hosting, not on gisti-ai.com (PaywallConfig.kt). */
export const POLICY_URLS = {
  terms: 'https://gisti-app.web.app/terms',
  privacy: 'https://gisti-app.web.app/privacy-policy',
} as const;

/** "Use Gisti in Claude" guide (the public MCP page). */
export const MCP_GUIDE_URL = 'https://gisti-ai.com/mcp/';

const URL_PATTERN = /\bhttps?:\/\/[^\s<>"'()]+/gi;
const TRAILING_PUNCTUATION = /[.,;:!?…»”’]+$/;

export function extractUrls(...texts: (string | null | undefined)[]): string[] {
  const found: string[] = [];
  for (const text of texts) {
    if (!text) continue;
    for (const match of text.matchAll(URL_PATTERN)) {
      const url = match[0].replace(TRAILING_PUNCTUATION, '');
      if (!found.includes(url)) found.push(url);
    }
  }
  return found;
}

/** `https://www.example.com/a/b` → `example.com`; the raw text when it does not parse. */
export function displayDomain(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return url;
  }
}
