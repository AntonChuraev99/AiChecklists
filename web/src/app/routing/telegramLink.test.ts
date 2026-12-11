import { describe, expect, it } from 'vitest';
import { parseTgLink, tgLinkStep } from './telegramLink';

describe('parseTgLink', () => {
  it('keeps a URL-safe token, trimmed', () => {
    expect(parseTgLink(' abcDEF_12-34xyz ')).toBe('abcDEF_12-34xyz');
  });

  it('drops anything that is not a token', () => {
    expect(parseTgLink(undefined)).toBeUndefined();
    expect(parseTgLink(42)).toBeUndefined();
    expect(parseTgLink('short')).toBeUndefined();
    expect(parseTgLink('has space inside')).toBeUndefined();
    expect(parseTgLink('<script>alert(1)</script>')).toBeUndefined();
    expect(parseTgLink('x'.repeat(129))).toBeUndefined();
  });
});

describe('tgLinkStep', () => {
  it('claims for a Google session, signs in an anonymous one, waits while loading', () => {
    expect(tgLinkStep('google')).toBe('claim');
    expect(tgLinkStep('anonymous')).toBe('sign_in');
    expect(tgLinkStep(undefined)).toBe('wait');
  });
});
