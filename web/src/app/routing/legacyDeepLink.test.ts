import { describe, expect, it } from 'vitest';
import { parseLegacyDeepLink } from './legacyDeepLink';
import { flag, idParam, isoDate, parsePlainSearch, stringifyPlainSearch } from './searchParams';

describe('parseLegacyDeepLink (wasm parseGalleryDeepLink parity)', () => {
  it('maps g=create&template to the template slug, keeping the utm_* params', () => {
    const search = parsePlainSearch(
      '?g=create&template=5-day-paris-packing-list&utm_source=gallery&utm_medium=web&utm_campaign=seo&ref=x',
    );
    expect(parseLegacyDeepLink(search)).toEqual({
      slug: '5-day-paris-packing-list',
      utm: { utm_source: 'gallery', utm_medium: 'web', utm_campaign: 'seo' },
    });
  });

  it('ignores links that are not gallery links', () => {
    expect(parseLegacyDeepLink(parsePlainSearch('?template=x'))).toBeNull();
    expect(parseLegacyDeepLink(parsePlainSearch('?g=open&template=x'))).toBeNull();
    expect(parseLegacyDeepLink(parsePlainSearch('?g=create&template=%20%20'))).toBeNull();
  });

  it('trims the slug and utm values, drops blank ones and caps them at 100 chars', () => {
    const long = 'a'.repeat(150);
    const result = parseLegacyDeepLink(parsePlainSearch(`?g=create&template=%20trip%20&utm_term=%20%20&utm_content=${long}`));
    expect(result).toEqual({ slug: 'trip', utm: { utm_content: 'a'.repeat(100) } });
  });

  it('keeps numeric-looking campaign values as plain strings in the new URL', () => {
    const result = parseLegacyDeepLink(parsePlainSearch('?g=create&template=trip&utm_term=123'));
    expect(stringifyPlainSearch({ use: true, ...result!.utm })).toBe('?use=1&utm_term=123');
  });
});

describe('search param helpers', () => {
  it('parses flags, ISO dates and numeric ids strictly', () => {
    expect(flag('1')).toBe(true);
    expect(flag('0')).toBeUndefined();
    expect(isoDate('2026-02-29')).toBeUndefined();
    expect(isoDate('2028-02-29')).toBe('2028-02-29');
    expect(idParam('12')).toBe(12);
    expect(idParam('0')).toBeNull();
    expect(idParam('12abc')).toBeNull();
  });

  it('omits undefined values when stringifying', () => {
    expect(stringifyPlainSearch({ create: undefined, upgrade: undefined })).toBe('');
  });
});
