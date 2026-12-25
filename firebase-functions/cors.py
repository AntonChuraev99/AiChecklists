"""CORS origin whitelist shared by all HTTP functions.

Kept dependency-free so unit tests can import it without initializing
firebase_admin (main.py creates a Firestore client at import time).
"""

ALLOWED_ORIGINS = {
    # The app moved to the app. subdomain in the 2026-07-01 root-swap (apex +
    # www now serve the SEO landing). This is the live app origin.
    "https://app.gisti-ai.com",
    # Legacy apex — kept in case an old tab / cached bundle is still on it.
    "https://gisti-ai.com",
    # The www alias 301-redirects to the apex before the app loads;
    # kept in the whitelist as belt-and-braces.
    "https://www.gisti-ai.com",
    # Local web dev server (Vite, web/vite.config.ts — port kept from the former
    # Compose/wasm dev server so the OPFS origin stays the same).
    "http://localhost:9090",
}

# Covers the legacy production URL (https://checklists.gisti.workers.dev) and
# Cloudflare Workers Builds preview deploys
# (https://<version>-checklists.gisti.workers.dev). The gisti.workers.dev
# subdomain belongs to this Cloudflare account, so any host under it is ours.
ALLOWED_ORIGIN_SUFFIX = ".gisti.workers.dev"


def origin_allowed(origin: str) -> bool:
    if origin in ALLOWED_ORIGINS:
        return True
    return origin.startswith("https://") and origin.endswith(ALLOWED_ORIGIN_SUFFIX)
