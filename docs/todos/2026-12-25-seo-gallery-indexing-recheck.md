# Deferred: re-check gallery indexing after the second SEO wave

**Created:** 2026-12-25
**Status:** deferred
**Blocking reason:** Google needs weeks to re-crawl and re-evaluate quality; nothing to measure before then.

## Resume trigger

**2027-01-20** (about 3–4 weeks after the landing deploy of 2026-12-25), or earlier if the owner asks «проверь индексацию».

## What shipped (what is being verified)

The second wave against «Crawled – currently not indexed» (`docs/solutions/seo-gallery-guide-field-crawled-not-indexed-2026-12-10.md`, section «Вторая волна»): a `guide` on all 81 EN templates, gallery links from the home page and `/mcp/`, `noindex` on the hi pages not listed in `landing-src/checklists/hi-indexable.json`, EN/HI switch, honest `lastmod`.

## How to check

Search Console, property `https://gisti-ai.com/` (not `sc-domain:` — it pulls in other subdomains), read-only via the browser as in `.claude/skills/healthcheck/SKILL.md` step 7.5:

1. **Indexing → Pages:** indexed vs not indexed, and the «Crawled – currently not indexed» drilldown. Compare by URL group, not the total: the 66 templates that got a guide in this wave vs the 15 from 2026-12-10. The 53 noindexed hi pages will move to «Excluded by noindex» — expected, not a regression.
2. **Performance, last four weeks:** which non-brand queries now reach `/checklists/` pages (brand «gisti» dominated before).
3. **Sitemaps:** the sitemap is read with the current URL count.
4. Write the numbers into the gitignored verification block of `docs/plans/2026-07-14-seo-organic-growth-strategy.md` — never into a tracked doc (public repo, leak gate).

## Decide after the check

- Guide pages get indexed and the rest do not → extend the same treatment (deeper hubs, more internal links).
- No movement on guide pages either → the bottleneck is domain authority: backlinks (Product Hunt, Pinterest, directories) over more content.
- A noindexed hi page shows up with impressions elsewhere, or the native review is done → add it to `hi-indexable.json` (see `docs/todos/2026-07-14-hindi-native-review.md`).

## Also verify

- Mobile web Google sign-in on a real phone (fix shipped 2026-12-25, `docs/solutions/web-infrastructure/web-mobile-google-redirect-account-link-2026-12-25.md`): sign in → pick an account → back on the app with a «Signed in as …» toast; Settings shows the email. If the owner has already confirmed it, tick this off.
