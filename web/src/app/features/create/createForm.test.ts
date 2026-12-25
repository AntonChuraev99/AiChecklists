import { describe, expect, it } from 'vitest';
import { classifyFailure, EMPTY_FIELDS, normaliseUrl, validateCreate } from './createForm';

const file = (name: string, type: string) => new File(['x'], name, { type });

describe('normaliseUrl', () => {
  it('adds https to a bare domain and keeps an explicit scheme', () => {
    expect(normaliseUrl(' example.com/recipes ')).toBe('https://example.com/recipes');
    expect(normaliseUrl('http://example.org')).toBe('http://example.org/');
  });

  it('rejects what cannot be a web page', () => {
    for (const bad of ['', 'not a url', 'localhost', 'ftp://example.com', 'javascript:alert(1)', 'https://.com']) {
      expect(normaliseUrl(bad)).toBeNull();
    }
  });
});

describe('validateCreate', () => {
  it('builds the contract input for each source', () => {
    const photo = file('a.jpg', 'image/jpeg');
    expect(validateCreate('photo', { ...EMPTY_FIELDS, photos: [photo] })).toEqual({ ok: true, input: { source: 'photo', files: [photo] } });
    expect(validateCreate('link', { ...EMPTY_FIELDS, url: 'example.com', focus: '  ' })).toEqual({
      ok: true,
      input: { source: 'link', url: 'https://example.com/', focus: null },
    });
    expect(validateCreate('text', { ...EMPTY_FIELDS, text: ' pack ' })).toEqual({ ok: true, input: { source: 'text', text: 'pack' } });
  });

  it('names the missing or wrong input instead of sending it', () => {
    expect(validateCreate('link', EMPTY_FIELDS)).toEqual({ ok: false, error: 'empty_url' });
    expect(validateCreate('link', { ...EMPTY_FIELDS, url: 'nope' })).toEqual({ ok: false, error: 'invalid_url' });
    expect(validateCreate('text', { ...EMPTY_FIELDS, text: '   ' })).toEqual({ ok: false, error: 'empty_text' });
    expect(validateCreate('pdf', EMPTY_FIELDS)).toEqual({ ok: false, error: 'no_file' });
    expect(validateCreate('pdf', { ...EMPTY_FIELDS, pdf: file('a.png', 'image/png') })).toEqual({ ok: false, error: 'unsupported_file' });
    expect(validateCreate('file', { ...EMPTY_FIELDS, file: file('notes.md', '') })).toMatchObject({ ok: true });
    expect(validateCreate('voice', EMPTY_FIELDS)).toEqual({ ok: false, error: 'no_recording' });
  });
});

describe('classifyFailure', () => {
  it('turns 402 into the credits banner and keeps the numbers', () => {
    expect(classifyFailure({ ok: false, reason: 'insufficient_credits', required: 20, available: 0 })).toEqual({
      kind: 'credits',
      required: 20,
      available: 0,
    });
  });

  it('separates sign-in, plan limits, field errors, offline and server failures', () => {
    expect(classifyFailure({ ok: false, reason: 'sign_in_required' })).toEqual({ kind: 'sign_in' });
    expect(classifyFailure({ ok: false, reason: 'free_checklist_limit', limit: 5 })).toEqual({
      kind: 'limit',
      reason: 'free_checklist_limit',
      limit: 5,
    });
    expect(classifyFailure({ ok: false, reason: 'file_too_large', maxBytes: 10 })).toEqual({ kind: 'field', error: 'file_too_large' });
    expect(classifyFailure({ ok: false, reason: 'error', error: { kind: 'offline' } })).toEqual({ kind: 'offline' });
    expect(classifyFailure({ ok: false, reason: 'ai_unavailable' })).toEqual({ kind: 'server' });
  });
});
