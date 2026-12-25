import { describe, expect, it } from 'vitest';
import { rank, score, taskQuery } from './paletteSearch';

const entries = [
  { id: 'inbox', label: 'Inbox' },
  { id: 'today', label: 'Today' },
  { id: 'trip', label: 'Delhi trip packing' },
  { id: 'groceries', label: 'Groceries', keywords: ['shopping'] },
  { id: 'new', label: 'New list' },
];

describe('score', () => {
  it('prefers label prefix, then word prefix, then substring, then keyword', () => {
    expect(score(entries[0]!, 'inbox')).toBe(100);
    expect(score(entries[0]!, 'inb')).toBe(80);
    expect(score(entries[2]!, 'trip')).toBe(60);
    expect(score(entries[2]!, 'acki')).toBe(40);
    expect(score(entries[3]!, 'shop')).toBe(20);
    expect(score(entries[3]!, 'zzz')).toBe(0);
  });

  it('ignores case and surrounding spaces', () => {
    expect(score(entries[1]!, '  TOD ')).toBe(80);
  });
});

describe('rank', () => {
  it('drops non-matches and sorts best first, keeping order on ties', () => {
    // "Today" (label prefix) > "trip" (word prefix) > "New list" (substring); "Inbox" drops out.
    expect(rank(entries, 't', 10).map((e) => e.id)).toEqual(['today', 'trip', 'new']);
    expect(rank(entries, 'li', 10).map((e) => e.id)).toEqual(['new']);
    expect(rank(entries, 'pack', 10).map((e) => e.id)).toEqual(['trip']);
  });

  it('returns the first entries in order when the query is empty', () => {
    expect(rank(entries, '', 3).map((e) => e.id)).toEqual(['inbox', 'today', 'trip']);
  });
});

describe('taskQuery', () => {
  it('asks the store only for two characters or more', () => {
    expect(taskQuery(' a ')).toBeNull();
    expect(taskQuery(' ab ')).toBe('ab');
  });
});
