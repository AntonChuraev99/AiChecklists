import { describe, expect, it } from 'vitest';
import { updateAction } from './updateActions';

describe('updateAction', () => {
  it('maps the v1 feed links the web can serve', () => {
    expect(updateAction('gisti://ai_chat')).toEqual({ kind: 'chat' });
    expect(updateAction('gisti://calendar')).toEqual({ kind: 'route', to: '/calendar' });
    expect(updateAction('gisti://templates')).toEqual({ kind: 'route', to: '/templates' });
    expect(updateAction('gisti://home')).toEqual({ kind: 'route', to: '/inbox' });
    expect(updateAction('gisti://analyze')).toEqual({ kind: 'create', source: 'photo' });
    expect(updateAction('gisti://create')).toEqual({ kind: 'create', source: 'photo' });
    expect(updateAction('gisti://paywall')).toEqual({ kind: 'upgrade' });
  });

  it('hides links with no web screen and anything that is not gisti:// or https', () => {
    expect(updateAction('gisti://widget_instruction')).toBeNull();
    expect(updateAction('gisti://subscription_status')).toBeNull();
    expect(updateAction('javascript:alert(1)')).toBeNull();
    expect(updateAction('http://example.com')).toBeNull();
  });

  it('opens https links as external', () => {
    expect(updateAction('https://gisti-ai.com/mcp/')).toEqual({ kind: 'external', href: 'https://gisti-ai.com/mcp/' });
  });
});
