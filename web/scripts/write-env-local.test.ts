import { describe, expect, it } from 'vitest';
import { envLocalText, parseProperties } from './write-env-local.mjs';

describe('write-env-local', () => {
  it('maps local.properties keys to Vite env names and uses the DEBUG Amplitude key', () => {
    const props = parseProperties(
      [
        '# comment',
        'FIREBASE_WEB_API_KEY = key\\:1',
        'FIREBASE_WEB_APP_ID=1:2:web:3',
        'AMPLITUDE_KEY=prod',
        'AMPLITUDE_DEBUG_KEY=debug',
        '',
      ].join('\n'),
    );
    const { text, missing } = envLocalText(props);
    expect(text).toContain('VITE_FIREBASE_API_KEY=key:1\n');
    expect(text).toContain('VITE_FIREBASE_APP_ID=1:2:web:3\n');
    expect(text).toContain('VITE_AMPLITUDE_KEY=debug\n');
    expect(text).not.toContain('prod');
    expect(missing).toEqual(['FIREBASE_WEB_MEASUREMENT_ID']);
  });
});
