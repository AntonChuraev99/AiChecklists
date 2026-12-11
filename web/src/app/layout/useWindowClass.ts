import { useSyncExternalStore } from 'react';

/** DESIGN_SPEC §2 window classes. Queries are in rem, like the Tailwind breakpoints, so zoom works. */
export type WindowClass = 'compact' | 'medium' | 'expanded' | 'wide';

const QUERIES: [WindowClass, string][] = [
  ['wide', '(min-width: 90rem)'],
  ['expanded', '(min-width: 64rem)'],
  ['medium', '(min-width: 40rem)'],
];

function current(): WindowClass {
  if (typeof window === 'undefined' || !window.matchMedia) return 'expanded';
  for (const [cls, query] of QUERIES) if (window.matchMedia(query).matches) return cls;
  return 'compact';
}

function subscribe(notify: () => void): () => void {
  const lists = QUERIES.map(([, q]) => window.matchMedia(q));
  lists.forEach((l) => l.addEventListener('change', notify));
  return () => lists.forEach((l) => l.removeEventListener('change', notify));
}

export function useWindowClass(): WindowClass {
  return useSyncExternalStore(subscribe, current, () => 'expanded');
}

export const atLeast = (cls: WindowClass, min: WindowClass): boolean => {
  const order: WindowClass[] = ['compact', 'medium', 'expanded', 'wide'];
  return order.indexOf(cls) >= order.indexOf(min);
};
