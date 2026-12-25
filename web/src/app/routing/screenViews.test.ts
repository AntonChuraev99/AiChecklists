import { describe, expect, it } from 'vitest';
import { screenOf } from './screenViews';

describe('screenOf', () => {
  it.each([
    ['/inbox', 'inbox'],
    ['/today', 'today'],
    ['/calendar', 'calendar'],
    ['/projects', 'projects'],
    ['/p/2', 'checklist_detail'],
    ['/p/2/fill/7', 'fill_detail'],
    ['/templates', 'templates'],
    ['/templates/trip', 'template_preview'],
    ['/updates', 'update_feed'],
    ['/settings', 'settings'],
    ['/settings/account', 'settings'],
    ['/signin', 'sign_in'],
  ])('%s is %s', (path, name) => {
    expect(screenOf(path)?.name).toBe(name);
  });

  it.each(['/', '/chat', '/chat/abc', '/create', '/upgrade', '/p', '/no/such/page'])('%s is no screen', (path) => {
    expect(screenOf(path)).toBeNull();
  });

  it('keeps the screen when a task opens beside it', () => {
    expect(screenOf('/inbox/t/a1')).toEqual(screenOf('/inbox'));
    expect(screenOf('/today/t/a1')).toEqual(screenOf('/today'));
    expect(screenOf('/calendar/t/a1')).toEqual(screenOf('/calendar'));
    expect(screenOf('/p/2/t/a1')).toEqual(screenOf('/p/2'));
    expect(screenOf('/p/2/fill/7/t/a1')).toEqual(screenOf('/p/2/fill/7'));
  });

  it('is a new screen for another project, fill or template', () => {
    expect(screenOf('/p/2')?.key).not.toBe(screenOf('/p/3')?.key);
    expect(screenOf('/p/2/fill/7')?.key).not.toBe(screenOf('/p/2/fill/8')?.key);
    expect(screenOf('/templates/a')?.key).not.toBe(screenOf('/templates/b')?.key);
  });
});
