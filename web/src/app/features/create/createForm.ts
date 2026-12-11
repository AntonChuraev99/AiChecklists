// Create with AI (DESIGN_SPEC §6.10): field validation per source and the classification of a
// failure into what the dialog shows. Pure — the dialog maps the result to i18n.

import type { CreateFailure, CreateInput, CreateSource, Failure, StoreError } from '../../../data/contract';

export interface CreateFields {
  photos: File[];
  pdf: File | null;
  file: File | null;
  url: string;
  focus: string;
  text: string;
  audio: Blob | null;
}

export const EMPTY_FIELDS: CreateFields = { photos: [], pdf: null, file: null, url: '', focus: '', text: '', audio: null };

export type FieldError = 'empty_url' | 'invalid_url' | 'empty_text' | 'no_file' | 'no_recording' | 'unsupported_file';

export type Validation = { ok: true; input: CreateInput } | { ok: false; error: FieldError };

/** What the file pickers accept, per source (`accept` attribute and the drop-zone check). */
export const ACCEPT: Record<'photo' | 'pdf' | 'file', string> = {
  photo: 'image/*',
  pdf: 'application/pdf,.pdf',
  file: 'text/*,.txt,.md,.csv,.json',
};

export function acceptsFile(source: 'photo' | 'pdf' | 'file', file: { name: string; type: string }): boolean {
  const name = file.name.toLowerCase();
  switch (source) {
    case 'photo':
      return file.type.startsWith('image/');
    case 'pdf':
      return file.type === 'application/pdf' || name.endsWith('.pdf');
    case 'file':
      return file.type.startsWith('text/') || ['.txt', '.md', '.csv', '.json'].some((ext) => name.endsWith(ext));
  }
}

/**
 * Normalises a typed link: trims, adds `https://` when the scheme is missing, and requires an
 * http(s) URL whose host has a dot. Returns null when it cannot be a web page address.
 */
export function normaliseUrl(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed || /\s/.test(trimmed)) return null;
  const withScheme = /^[a-z][a-z0-9+.-]*:/i.test(trimmed) ? trimmed : `https://${trimmed}`;
  try {
    const url = new URL(withScheme);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') return null;
    if (!url.hostname.includes('.') || url.hostname.startsWith('.') || url.hostname.endsWith('.')) return null;
    return url.href;
  } catch {
    return null;
  }
}

export function validateCreate(source: CreateSource, fields: CreateFields): Validation {
  switch (source) {
    case 'photo':
      if (fields.photos.length === 0) return { ok: false, error: 'no_file' };
      if (!fields.photos.every((f) => acceptsFile('photo', f))) return { ok: false, error: 'unsupported_file' };
      return { ok: true, input: { source, files: fields.photos } };
    case 'pdf':
      if (!fields.pdf) return { ok: false, error: 'no_file' };
      if (!acceptsFile('pdf', fields.pdf)) return { ok: false, error: 'unsupported_file' };
      return { ok: true, input: { source, file: fields.pdf } };
    case 'file':
      if (!fields.file) return { ok: false, error: 'no_file' };
      if (!acceptsFile('file', fields.file)) return { ok: false, error: 'unsupported_file' };
      return { ok: true, input: { source, file: fields.file } };
    case 'link': {
      if (!fields.url.trim()) return { ok: false, error: 'empty_url' };
      const url = normaliseUrl(fields.url);
      if (!url) return { ok: false, error: 'invalid_url' };
      const focus = fields.focus.trim();
      return { ok: true, input: { source, url, focus: focus || null } };
    }
    case 'text': {
      const text = fields.text.trim();
      if (!text) return { ok: false, error: 'empty_text' };
      return { ok: true, input: { source, text } };
    }
    case 'voice':
      if (!fields.audio) return { ok: false, error: 'no_recording' };
      return { ok: true, input: { source, audio: fields.audio } };
  }
}

/** How the dialog presents a failed request. */
export type CreateProblem =
  | { kind: 'credits'; required: number; available: number }
  | { kind: 'sign_in' }
  | { kind: 'limit'; reason: Extract<CreateFailure, { limit: number }>['reason']; limit: number }
  | { kind: 'field'; error: 'invalid_url' | 'unsupported_file' | 'file_too_large' }
  | { kind: 'nothing_found' }
  | { kind: 'offline' }
  | { kind: 'server' };

export function classifyFailure(failure: CreateFailure | Failure): CreateProblem {
  switch (failure.reason) {
    case 'insufficient_credits':
      return { kind: 'credits', required: failure.required, available: failure.available };
    case 'sign_in_required':
      return { kind: 'sign_in' };
    case 'invalid_url':
    case 'unsupported_file':
    case 'file_too_large':
      return { kind: 'field', error: failure.reason };
    case 'nothing_found':
      return { kind: 'nothing_found' };
    case 'ai_unavailable':
      return { kind: 'server' };
    case 'error':
      return errorProblem(failure.error);
    default:
      return { kind: 'limit', reason: failure.reason, limit: failure.limit };
  }
}

function errorProblem(error: StoreError): CreateProblem {
  return error.kind === 'offline' ? { kind: 'offline' } : { kind: 'server' };
}

/**
 * Whether the wallet can pay for one run before the request is sent. Premium users are charged
 * too (daily refill), so the check does not look at the plan.
 */
export function canAfford(credits: number, cost: number): boolean {
  return credits >= cost;
}
