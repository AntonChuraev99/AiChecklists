// AnalyticsPort: Firebase GA4 + Amplitude, dual-send — the former Compose/wasm web app's `__analytics*` bridges
// (init.js) with the same events and the same no-throw rule: a failure in one sink never affects the
// other, and nothing here ever throws into Kotlin.
import * as amplitude from '@amplitude/analytics-browser';
import type { FirebaseApp } from 'firebase/app';
import {
  getAnalytics,
  isSupported,
  logEvent,
  setUserId,
  setUserProperties,
  type Analytics,
} from 'firebase/analytics';
import { AnalyticsPort } from 'gisti-shared';

/**
 * `logEvent` without the typed GA4 overloads: the SDK types `screen_view` with `firebase_screen`,
 * while the former Compose/wasm web app (and every dashboard built on it) sends `screen_name`.
 */
const logAnyEvent = logEvent as (analytics: Analytics, name: string, params?: Record<string, unknown>) => void;

function parse(json: string): Record<string, unknown> {
  if (!json) return {};
  const value: unknown = JSON.parse(json);
  return value && typeof value === 'object' && !Array.isArray(value) ? (value as Record<string, unknown>) : {};
}

/**
 * Amplitude 2.x turns ON every autocapture feature that is not EXPLICITLY `false` — a partial
 * `{ sessions: true }` would also capture page views, attribution, forms, downloads and clicks,
 * events Android never sends. Only sessions stay on (parity with Android trackingSessionEvents).
 */
export const AMPLITUDE_AUTOCAPTURE = {
  sessions: true,
  pageViews: false,
  attribution: false,
  formInteractions: false,
  fileDownloads: false,
  elementInteractions: false,
} as const;

export class FirebaseAmplitudeAnalyticsPort implements AnalyticsPort {
  readonly [AnalyticsPort.Symbol] = true as const;
  private ga: Analytics | null = null;
  private amplitudeReady = false;

  constructor(app: FirebaseApp, amplitudeKey: string | undefined) {
    // getAnalytics() throws where GA4 cannot run (no cookies, some WebViews); events fired before
    // it is ready are dropped — only the first splash events, as on the former Compose/wasm web app.
    isSupported()
      .then((ok) => {
        if (!ok) {
          console.warn('[Analytics] not supported in this environment');
          return;
        }
        this.ga = getAnalytics(app);
      })
      .catch((error: unknown) => console.warn('[Analytics] init failed', error));

    if (!amplitudeKey) {
      console.warn('[Amplitude] VITE_AMPLITUDE_KEY is not set — Amplitude disabled (GA4 unaffected)');
      return;
    }
    try {
      amplitude.init(amplitudeKey, { serverZone: 'US', autocapture: AMPLITUDE_AUTOCAPTURE });
      this.amplitudeReady = true;
    } catch (error) {
      console.warn('[Amplitude] init failed', error);
    }
  }

  logEvent(name: string, paramsJson: string): void {
    this.toBoth(
      'logEvent',
      (ga) => logEvent(ga, name, parse(paramsJson)),
      () => amplitude.track(name, parse(paramsJson)),
    );
  }

  screenView(name: string): void {
    // `screen_name`, as the former Compose/wasm web app sent it (dashboards are built on that parameter).
    this.toBoth(
      'screenView',
      (ga) => logAnyEvent(ga, 'screen_view', { screen_name: name }),
      () => amplitude.track('screen_view', { screen_name: name }),
    );
  }

  setUserId(userId: string): void {
    this.toBoth(
      'setUserId',
      (ga) => setUserId(ga, userId),
      () => amplitude.setUserId(userId),
    );
  }

  setUserProperties(propertiesJson: string): void {
    this.toBoth(
      'setUserProperties',
      (ga) => setUserProperties(ga, parse(propertiesJson)),
      () => {
        const identify = new amplitude.Identify();
        for (const [key, value] of Object.entries(parse(propertiesJson))) {
          identify.set(key, value as string | number | boolean);
        }
        amplitude.identify(identify);
      },
    );
  }

  private toBoth(what: string, ga: (analytics: Analytics) => void, amp: () => void): void {
    try {
      if (this.ga) ga(this.ga);
    } catch (error) {
      console.warn(`[Analytics] ${what}`, error);
    }
    if (!this.amplitudeReady) return;
    try {
      amp();
    } catch (error) {
      console.warn(`[Amplitude] ${what}`, error);
    }
  }
}
