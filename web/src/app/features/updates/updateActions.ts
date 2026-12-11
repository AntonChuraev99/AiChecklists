// Update Feed CTA deep links (UpdatePostAction, the CTA whitelist of the updates-feed rule) mapped
// to what the web can do. A link the web has no screen for is hidden rather than shown dead.
import type { CreateSource } from '../../../data/contract';

export type UpdateAction =
  | { kind: 'route'; to: '/inbox' | '/today' | '/calendar' | '/projects' | '/templates' | '/settings' }
  | { kind: 'chat' }
  | { kind: 'create'; source: CreateSource }
  | { kind: 'upgrade' }
  | { kind: 'external'; href: string };

export function updateAction(deepLink: string): UpdateAction | null {
  const link = deepLink.trim();
  if (/^https:\/\//.test(link)) return { kind: 'external', href: link };
  const m = /^gisti:\/\/([a-z_]+)/i.exec(link);
  if (!m) return null;
  switch (m[1]!.toLowerCase()) {
    case 'ai_chat':
    case 'chat':
      return { kind: 'chat' };
    case 'analyze':
    case 'create':
      return { kind: 'create', source: 'photo' };
    case 'templates':
      return { kind: 'route', to: '/templates' };
    case 'calendar':
      return { kind: 'route', to: '/calendar' };
    case 'today':
      return { kind: 'route', to: '/today' };
    case 'inbox':
    case 'home':
      return { kind: 'route', to: '/inbox' };
    case 'projects':
      return { kind: 'route', to: '/projects' };
    case 'settings':
      return { kind: 'route', to: '/settings' };
    case 'paywall':
    case 'premium':
      return { kind: 'upgrade' };
    default:
      return null;
  }
}
