import type { ReactNode } from 'react';
import { cx } from '../ui/cx';

/**
 * One screen inside the shell's `main`: a centred content column (max 760; `wide` for grids such as
 * the month calendar and the Projects/Templates galleries) and, beside it, an optional docked panel.
 * On narrow windows the panel is an overlay and takes no room here.
 */
export function PageLayout({ children, panel, wide }: { children: ReactNode; panel?: ReactNode; wide?: boolean }) {
  return (
    <div className="flex min-w-0 flex-1 items-start">
      <div className="min-w-0 flex-1">
        <div
          className={cx(
            'mx-auto w-full px-4 pt-5 pb-10 medium:px-6 expanded:pt-8',
            wide ? 'max-w-(--content-max-wide)' : 'max-w-(--content-max)',
          )}
        >
          {children}
        </div>
      </div>
      {panel}
    </div>
  );
}
