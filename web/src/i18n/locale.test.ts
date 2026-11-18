import { describe, expect, it } from 'vitest';
import { parseLocalePref, resolveLocale } from './locale';
import { selectPlural } from './runtime';

describe('locale resolution', () => {
  it('uses the explicit choice, else the first supported browser language, else EN', () => {
    expect(resolveLocale('ru', ['hi-IN'])).toBe('ru');
    expect(resolveLocale('system', ['de-DE', 'hi-IN', 'ru'])).toBe('hi');
    expect(resolveLocale('system', ['de-DE'])).toBe('en');
  });

  it('treats an unknown stored value as system', () => {
    expect(parseLocalePref('fr')).toBe('system');
    expect(parseLocalePref(null)).toBe('system');
    expect(parseLocalePref('hi')).toBe('hi');
  });
});

describe('selectPlural', () => {
  it('falls back to other when a category form is missing', () => {
    expect(selectPlural('ru', 3, { other: 'x' })).toBe('x');
    expect(selectPlural('ru', 3, { few: 'few', other: 'x' })).toBe('few');
  });
});
