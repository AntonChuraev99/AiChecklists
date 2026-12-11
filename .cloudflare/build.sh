#!/usr/bin/env bash
# Cloudflare Workers Builds — build script for the Gisti web app (React SPA in web/ over the
# shared Kotlin/JS data library, ADR 2026-11-18).
#
# Called from the Dashboard "Build command" field as: bash .cloudflare/build.sh
# Default deploy command stays `npx wrangler deploy` (master) / `npx wrangler versions upload`
# (other branches); both read `wrangler.jsonc` and upload `web/dist` as static assets.
#
# Pipeline:
#   1. JDK 17 (Temurin) — downloaded, not preinstalled.
#   2. ./gradlew :shared:jsBrowserProductionLibraryDistribution — the Kotlin/JS library the web
#      app imports (shared/build/dist/js/productionLibrary). No wasm, no Android build.
#   3. npm --prefix web ci && npm --prefix web run build — Vite build into web/dist
#      (prebuild generates design tokens + i18n from core/designsystem).
#   4. Verify web/dist/index.html + the 25 MiB per-file Static Assets limit.
#
# Environment: Ubuntu, Node 22 preinstalled, JDK NOT preinstalled.
# Limits: 20 min build timeout, 8 GB RAM, 20 GB disk.
#   See: https://developers.cloudflare.com/workers/ci-cd/builds/limits-and-pricing/
#
# Build variables (Cloudflare Builds → Settings → Variables and Secrets), mapped to Vite env:
#   FIREBASE_WEB_API_KEY        → VITE_FIREBASE_API_KEY
#   FIREBASE_WEB_APP_ID         → VITE_FIREBASE_APP_ID
#   FIREBASE_WEB_MEASUREMENT_ID → VITE_FIREBASE_MEASUREMENT_ID
#   AMPLITUDE_KEY               → VITE_AMPLITUDE_KEY (production ingestion key)
# Only "set / NOT SET" is logged, never a value. A missing Firebase key fails the build: the app
# cannot start without it (web/src/data/kotlin/firebaseApp.ts).
#
# Caching note:
#   Workers Builds cache only preserves built-in paths (.npm, .cache/yarn, etc).
#   Custom paths NOT supported as of 2026-05.
#   See: https://developers.cloudflare.com/workers/ci-cd/builds/build-caching/
#   That means JDK + Gradle user home are re-downloaded on every CI run; `npm ci` reuses ~/.npm.
#
# JVM memory: Gradle launcher 6 GiB, Kotlin daemon 4 GiB (kept from the wasm build; the JS IR
# link of the library is lighter than the wasm link).

set -euo pipefail

CACHE_DIR="$PWD/.ci-cache"
mkdir -p "$CACHE_DIR"

JDK_VERSION="17.0.13+11"
JDK_ENCODED="17.0.13%2B11"
JDK_TARBALL="OpenJDK17U-jdk_x64_linux_hotspot_17.0.13_11.tar.gz"
JDK_URL="https://github.com/adoptium/temurin17-binaries/releases/download/jdk-${JDK_ENCODED}/${JDK_TARBALL}"
JDK_HOME="$CACHE_DIR/jdk"

echo "::group::Setup JDK 17 (Temurin)"
if [ -x "$JDK_HOME/bin/java" ]; then
	echo "JDK already cached at $JDK_HOME"
else
	echo "Downloading JDK $JDK_VERSION..."
	mkdir -p "$JDK_HOME"
	curl -fsSL "$JDK_URL" -o /tmp/jdk.tar.gz
	tar -xzf /tmp/jdk.tar.gz -C "$JDK_HOME" --strip-components=1
	rm -f /tmp/jdk.tar.gz
fi
export JAVA_HOME="$JDK_HOME"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
echo "::endgroup::"

echo "::group::Resolve deploy environment"
# WORKERS_CI_BRANCH injected by Workers Builds since 2025-06.
# https://developers.cloudflare.com/workers/ci-cd/builds/configuration/#environment-variables
BRANCH="${WORKERS_CI_BRANCH:-unknown}"
if [ "$BRANCH" = "master" ]; then
	DEPLOY_ENV="production"
else
	DEPLOY_ENV="preview"
fi
echo "Branch: $BRANCH"
echo "Deploy env: $DEPLOY_ENV"
node --version
npm --version
echo "::endgroup::"

echo "::group::Build variables"
log_secret() {
	local name="$1"
	local value="${!name:-}"
	if [ -n "$value" ]; then
		echo "  $name: set"
	else
		echo "  $name: NOT SET"
	fi
}
log_secret FIREBASE_WEB_API_KEY
log_secret FIREBASE_WEB_APP_ID
log_secret FIREBASE_WEB_MEASUREMENT_ID
log_secret AMPLITUDE_KEY
if [ -z "${FIREBASE_WEB_API_KEY:-}" ] || [ -z "${FIREBASE_WEB_APP_ID:-}" ]; then
	echo "ERROR: FIREBASE_WEB_API_KEY and FIREBASE_WEB_APP_ID are required — the web app cannot start without them." >&2
	exit 1
fi
# Gradle's settings read local.properties when it exists; the Android SDK is not needed for the
# JS library, so only a placeholder is written (no secrets go to disk).
if [ ! -f local.properties ]; then
	echo "sdk.dir=/dev/null" > local.properties
fi
echo "::endgroup::"

echo "::group::Gradle :shared:jsBrowserProductionLibraryDistribution"
export GRADLE_USER_HOME="$CACHE_DIR/gradle"
export GRADLE_OPTS="-Dorg.gradle.daemon=false -Dorg.gradle.parallel=true -Xmx6g -XX:MaxMetaspaceSize=1g -XX:+UseParallelGC"
KOTLIN_DAEMON_ARGS="-Xmx4g,-XX:MaxMetaspaceSize=512m,-XX:+UseParallelGC"
chmod +x ./gradlew
./gradlew --version
./gradlew :shared:jsBrowserProductionLibraryDistribution \
	--no-daemon --stacktrace --build-cache \
	"-Dkotlin.daemon.jvm.options=$KOTLIN_DAEMON_ARGS"
test -f shared/build/dist/js/productionLibrary/gisti-shared.mjs || {
	echo "ERROR: shared/build/dist/js/productionLibrary/gisti-shared.mjs missing after the Gradle build" >&2
	exit 1
}
echo "::endgroup::"

echo "::group::npm ci (web)"
npm --prefix web ci --no-audit --no-fund
echo "::endgroup::"

echo "::group::Vite build (web)"
VITE_FIREBASE_API_KEY="$FIREBASE_WEB_API_KEY" \
VITE_FIREBASE_APP_ID="$FIREBASE_WEB_APP_ID" \
VITE_FIREBASE_MEASUREMENT_ID="${FIREBASE_WEB_MEASUREMENT_ID:-}" \
VITE_AMPLITUDE_KEY="${AMPLITUDE_KEY:-}" \
	npm --prefix web run build
echo "::endgroup::"

echo "::group::Verify dist + 25 MiB per-file limit"
DIST_DIR="web/dist"
test -f "$DIST_DIR/index.html" || { echo "ERROR: index.html missing in $DIST_DIR" >&2; ls -la "$DIST_DIR" || true; exit 1; }
test -f "$DIST_DIR/_headers" || { echo "ERROR: _headers missing in $DIST_DIR (expected from web/public)" >&2; exit 1; }

# Cloudflare Workers Static Assets: 25 MiB max per file.
# https://developers.cloudflare.com/workers/static-assets/limits-and-pricing/
MAX_BYTES=$(find "$DIST_DIR" -type f -printf '%s\n' | sort -n | tail -1)
LIMIT=$((25 * 1024 * 1024))
if [ "$MAX_BYTES" -gt "$LIMIT" ]; then
	echo "ERROR: file > 25 MiB ($MAX_BYTES bytes) — Cloudflare assets will reject upload." >&2
	echo "Largest files:" >&2
	find "$DIST_DIR" -type f -printf '%s\t%p\n' | sort -n | tail -5 >&2
	exit 1
fi

echo "Dist size:"
du -sh "$DIST_DIR"
echo "Largest files:"
find "$DIST_DIR" -type f -printf '%s\t%p\n' | sort -n | tail -5
echo "::endgroup::"

echo "Build OK — wrangler deploy will pick up $DIST_DIR via wrangler.jsonc"
