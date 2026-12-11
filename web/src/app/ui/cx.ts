/**
 * Joins class names, dropping falsy parts. No tailwind-merge: never pass two utilities for the same
 * property and expect the later one to win — pick one with a condition instead.
 */
export function cx(...parts: (string | false | null | undefined)[]): string {
  return parts.filter(Boolean).join(' ');
}
