import { describe, expect, it } from 'vitest';
import { UPGRADE_SOURCES } from '../../../data/contract';
import { contextLine, paywallSourceOf } from './upgradeModel';

describe('paywallSourceOf', () => {
  it.each([
    ['limit_checklists', 'checklist_limit'],
    ['limit_fills', 'detail_fill_limit'],
    ['limit_reminders', 'detail_item_reminder_limit'],
    ['limit_weekly', 'weekly_limit'],
    ['insufficient_credits', 'chat_insufficient_credits'],
    ['create_credits', 'analyze_insufficient_credits'],
    ['update_feed', 'update_feed'],
    ['direct', 'unknown'],
  ] as const)('%s is the app source %s', (source, app) => {
    expect(paywallSourceOf(source)).toBe(app);
  });

  it('keeps every entry distinct', () => {
    expect(new Set(UPGRADE_SOURCES.map(paywallSourceOf)).size).toBe(UPGRADE_SOURCES.length);
  });

  it('explains the credits refusal from Create with AI like the one from the chat', () => {
    expect(contextLine('create_credits', undefined, undefined)).toEqual({ key: 'credits' });
  });
});
