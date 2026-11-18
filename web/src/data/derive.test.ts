import { describe, expect, it } from 'vitest';
import { inboxSectionOf, paletteIndex } from './derive';

describe('paletteIndex (GistiColors.paletteIndex parity)', () => {
  it('maps small ids by plain modulo', () => {
    expect([0, 1, 2, 5, 6, 7].map((id) => paletteIndex(id))).toEqual([0, 1, 2, 5, 0, 1]);
  });

  it('mixes the high word like key xor (key ushr 32)', () => {
    // Kotlin: key = 2^32 + 3 → mixed = 2^32 + (3 xor 1) = 4294967298 → mod 6 = 0
    expect(paletteIndex(2 ** 32 + 3)).toBe(4294967298 % 6);
    // key = 5 * 2^32 + 9 → mixed = 5 * 2^32 + (9 xor 5) = 21474836492 → mod 6
    expect(paletteIndex(5 * 2 ** 32 + 9)).toBe(21474836492 % 6);
  });
});

describe('inboxSectionOf', () => {
  // 2026-11-18 09:00 local time
  const now = new Date(2026, 10, 18, 9, 0).getTime();
  const at = (h: number, dayOffset = 0) => new Date(2026, 10, 18 + dayOffset, h, 0).getTime();

  it('sorts by the due instant: repeat occurrence first, else the reminder', () => {
    expect(inboxSectionOf({ reminderAt: null, repeatNextAt: null }, now)).toBe('ANYTIME');
    expect(inboxSectionOf({ reminderAt: at(8), repeatNextAt: null }, now)).toBe('OVERDUE');
    expect(inboxSectionOf({ reminderAt: at(23), repeatNextAt: null }, now)).toBe('TODAY');
    expect(inboxSectionOf({ reminderAt: at(0, 1), repeatNextAt: null }, now)).toBe('UPCOMING');
    expect(inboxSectionOf({ reminderAt: at(8), repeatNextAt: at(10, 2) }, now)).toBe('UPCOMING');
  });
});
