import { describe, expect, it } from 'vitest';
import { interpretKey, type KeyInput } from './shortcuts';

const key = (k: string, over: Partial<KeyInput> = {}): KeyInput => ({
  key: k,
  metaKey: false,
  ctrlKey: false,
  altKey: false,
  inTextField: false,
  ...over,
});

describe('interpretKey', () => {
  it('maps single keys', () => {
    expect(interpretKey(key('q'), false, true).action).toBe('quick_add');
    expect(interpretKey(key('J'), false, true).action).toBe('next');
    expect(interpretKey(key('ArrowUp'), false, true).action).toBe('prev');
    expect(interpretKey(key('x'), false, true).action).toBe('complete');
    expect(interpretKey(key('?'), false, true).action).toBe('help');
  });

  it('runs G then I/T/C/P as a two-key sequence', () => {
    const first = interpretKey(key('g'), false, true);
    expect(first).toEqual({ action: null, pendingG: true });
    expect(interpretKey(key('p'), first.pendingG, true)).toEqual({ action: 'go_projects', pendingG: false });
    expect(interpretKey(key('z'), true, true)).toEqual({ action: null, pendingG: false });
  });

  it('never fires single keys while typing or when they are turned off', () => {
    expect(interpretKey(key('q', { inTextField: true }), false, true).action).toBeNull();
    expect(interpretKey(key('q'), false, false).action).toBeNull();
    expect(interpretKey(key('i', { inTextField: true }), true, true)).toEqual({ action: null, pendingG: false });
  });

  it('keeps Cmd/Ctrl K working everywhere, and ignores other modified keys', () => {
    expect(interpretKey(key('k', { metaKey: true, inTextField: true }), false, false).action).toBe('palette');
    expect(interpretKey(key('K', { ctrlKey: true }), false, true).action).toBe('palette');
    expect(interpretKey(key('q', { ctrlKey: true }), false, true).action).toBeNull();
  });
});
