// Pure projections shared by the mock store (and usable by the Kotlin adapter's tests): they mirror
// Kotlin rules so the mock behaves like the real thing. Each names its Kotlin source.

import type { EpochMs, InboxSectionKind } from './contract';

/**
 * Avatar palette index for a checklist id — GistiColors.paletteIndex(key, size):
 * `(key xor (key ushr 32)) mod size`, computed without 64-bit ints for any safe positive id.
 */
export function paletteIndex(id: number, size = 6): number {
  if (!Number.isSafeInteger(id) || id < 0) throw new RangeError(`paletteIndex: unsupported id ${id}`);
  const hi = Math.floor(id / 2 ** 32);
  const lo = id % 2 ** 32;
  const mixedLow = (lo ^ hi) >>> 0;
  // (hi * 2^32 + mixedLow) mod size, with 2^32 reduced first so nothing leaves the safe range.
  return ((hi % size) * (2 ** 32 % size) + (mixedLow % size)) % size;
}

/** The instant a task is "due": the next occurrence of a repeat, else the one-shot reminder. */
export function dueAt(task: { reminderAt: EpochMs | null; repeatNextAt: EpochMs | null }): EpochMs | null {
  return task.repeatNextAt ?? task.reminderAt;
}

/** End (exclusive) of the local calendar day that contains `now`. */
export function endOfLocalDay(now: EpochMs): EpochMs {
  const d = new Date(now);
  return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1).getTime();
}

/** Start of the local calendar day that contains `now`. */
export function startOfLocalDay(now: EpochMs): EpochMs {
  const d = new Date(now);
  return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
}

/** InboxSectionKind rule (feature/home InboxSections.kt): passed → OVERDUE, rest of today → TODAY. */
export function inboxSectionOf(
  task: { reminderAt: EpochMs | null; repeatNextAt: EpochMs | null },
  now: EpochMs,
): InboxSectionKind {
  const due = dueAt(task);
  if (due === null) return 'ANYTIME';
  if (due < now) return 'OVERDUE';
  if (due < endOfLocalDay(now)) return 'TODAY';
  return 'UPCOMING';
}

export const INBOX_SECTION_ORDER: readonly InboxSectionKind[] = ['OVERDUE', 'TODAY', 'UPCOMING', 'ANYTIME'];
