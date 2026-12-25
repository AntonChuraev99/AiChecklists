// RemoteConfigPort on Firebase Remote Config (client template). Defaults are NOT duplicated here:
// a key Remote Config has no value for (source `static`) answers null and Kotlin applies
// RemoteConfigDefaults — the "fourth config layer" of init.js (`rc.defaultConfig`) is gone.
import type { FirebaseApp } from 'firebase/app';
import { fetchAndActivate, getRemoteConfig, getValue, type RemoteConfig } from 'firebase/remote-config';
import { RemoteConfigPort } from 'gisti-shared';

/** 12 hours — matches Android and the former Compose/wasm web app. */
const MINIMUM_FETCH_INTERVAL_MS = 43_200_000;

export class FirebaseRemoteConfigPort implements RemoteConfigPort {
  readonly [RemoteConfigPort.Symbol] = true as const;
  private readonly rc: RemoteConfig;

  constructor(app: FirebaseApp) {
    this.rc = getRemoteConfig(app);
    this.rc.settings.minimumFetchIntervalMillis = MINIMUM_FETCH_INTERVAL_MS;
  }

  async fetchAndActivate(): Promise<boolean> {
    // Rejects on a failed fetch (Kotlin reports it); `false` = the fetched config was already active.
    await fetchAndActivate(this.rc);
    return true;
  }

  getValue(key: string): string | null {
    const value = getValue(this.rc, key);
    return value.getSource() === 'static' ? null : value.asString();
  }
}
