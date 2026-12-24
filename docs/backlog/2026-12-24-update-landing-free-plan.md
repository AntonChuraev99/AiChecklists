# Update the free plan on the landing page

**Status:** open · **Created:** 2026-12-24 · **Where:** `landing/index.html`, live at `https://gisti-ai.com/`

The owner asked on 2026-12-24 to do this after the release of 1.28. <!-- docs-leak-scan: reviewed — published Free plan limits, visible in the app and on the page -->

## To do

1. **AI credits.** The page promises 10 AI credits a day on the free plan. The app gives 100 once, with no refill. Say "100 AI credits to start" in three places: the Free card in `#pricing`, the answer to "Is there a free AI to-do list app?", and the same answer in the JSON-LD block at the top. The Premium card is right.
2. **Reminders.** The limit in the source is already 5 active reminders (commit `c0f06e53`), the live page still says 10. It goes live with the same deploy.
3. **Deploy** with the owner's yes: `npx wrangler@4 whoami` first (personal account), then `npx wrangler@4 deploy -c wrangler.landing.jsonc`. A push to `master` does not deploy this page.
4. Check the live page for both numbers after the deploy.
