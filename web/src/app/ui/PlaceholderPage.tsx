import type { ReactNode } from 'react';
import { useLocation } from '@tanstack/react-router';
import { useT } from '../providers/LocaleProvider';

/**
 * A route that step 3.4 has not built yet: the real heading, one quiet line, and the resolved path
 * (data, not copy) so a reviewer can see which route matched.
 */
export function PlaceholderPage({ title, children }: { title: string; children?: ReactNode }) {
  const t = useT();
  const { pathname } = useLocation();
  return (
    <section aria-labelledby="page-title" className="flex flex-col gap-3">
      <h1 id="page-title" className="text-headline-medium text-on-surface">
        {title}
      </h1>
      <p className="max-w-(--measure) text-body-large text-on-surface-variant">{t.web_placeholder_body()}</p>
      <p>
        <code className="inline-block max-w-full truncate rounded-xs bg-surface-recessed px-2 py-0.5 align-middle text-body-small text-on-surface-variant">
          {pathname}
        </code>
      </p>
      {children}
    </section>
  );
}
