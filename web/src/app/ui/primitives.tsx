// Small DS pieces (bundle.css `g-*` → React): Kbd, ListAvatar, Progress, RoundCheckbox, Switch,
// AssistantMark, Sheet, TaskList, GroupPlate, SectionHeader, InlineNotice, Skeleton, EmptyState.
import { useState, type ButtonHTMLAttributes, type ReactNode } from 'react';
import { cx } from './cx';
import { AlertIcon, ChatIcon } from './icons';

/** `plain` = no chip, the colour of the control it sits in (top bar). */
export function Kbd({ children, className, plain }: { children: ReactNode; className?: string; plain?: boolean }) {
  return (
    <kbd
      className={cx(
        'rounded-xs py-0.5 font-sans text-label-small',
        plain ? 'px-0.5' : 'bg-surface-recessed px-1.5 text-on-surface-variant',
        className,
      )}
    >
      {children}
    </kbd>
  );
}

const TINTS = [
  'bg-avatar-tint-green text-avatar-ink-green',
  'bg-avatar-tint-blue text-avatar-ink-blue',
  'bg-avatar-tint-peach text-avatar-ink-peach',
  'bg-avatar-tint-lilac text-avatar-ink-lilac',
  'bg-avatar-tint-pink text-avatar-ink-pink',
  'bg-avatar-tint-amber text-avatar-ink-amber',
] as const;
const DOTS = [
  'bg-avatar-ink-green',
  'bg-avatar-ink-blue',
  'bg-avatar-ink-peach',
  'bg-avatar-ink-lilac',
  'bg-avatar-ink-pink',
  'bg-avatar-ink-amber',
] as const;

export function paletteDot(index: number): string {
  return DOTS[((index % DOTS.length) + DOTS.length) % DOTS.length]!;
}

/** The marker of a list: the app icon's tilted tile in the list colour. */
export function ListMark({ paletteIndex, size = 12 }: { paletteIndex: number; size?: 8 | 12 }) {
  return (
    <span
      aria-hidden="true"
      className={cx('shrink-0 -rotate-9', size === 12 ? 'size-3 rounded-[4px]' : 'size-2 rounded-[2.5px]', paletteDot(paletteIndex))}
    />
  );
}

/** A list's tile: at 20 the bare marker, larger = GistiAvatarTile (pastel tint + monogram). */
export function ListAvatar({ name, paletteIndex, size = 24 }: { name: string; paletteIndex: number; size?: 20 | 24 | 40 }) {
  if (size === 20) {
    return (
      <span aria-hidden="true" className="grid size-5 shrink-0 place-items-center">
        <ListMark paletteIndex={paletteIndex} />
      </span>
    );
  }
  const monogram = Array.from(name.trim())[0]?.toLocaleUpperCase() ?? '';
  const box = size === 40 ? 'size-10 rounded-sm text-title-medium' : 'size-6 rounded-[7px] text-label-medium';
  return (
    <span aria-hidden="true" className={cx('grid shrink-0 place-items-center font-bold', box, TINTS[paletteIndex % TINTS.length])}>
      {monogram}
    </span>
  );
}

export function Progress({ value, max, label, className }: { value: number; max: number; label: string; className?: string }) {
  const pct = max > 0 ? Math.round((value / max) * 100) : 0;
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={max}
      aria-valuenow={value}
      className={cx('h-[5px] overflow-hidden rounded-pill bg-surface-container-high', className)}
    >
      <i className={cx('block h-full', value >= max && max > 0 ? 'bg-success' : 'bg-primary')} style={{ width: `${pct}%` }} />
    </div>
  );
}

/** The launcher tile as a checkbox, 22 grid. */
function CheckTile({ checked, size }: { checked: boolean; size: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 22 22" fill="none" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {checked ? (
        <>
          <rect x="2.2" y="2.2" width="17.6" height="17.6" rx="4.8" className="fill-primary" />
          <path d="M6.8 11.2l3 3 5.6-6.3" strokeWidth="2.1" className="stroke-on-primary" />
        </>
      ) : (
        <rect
          x="3"
          y="3"
          width="16"
          height="16"
          rx="4"
          strokeWidth="1.75"
          className="stroke-outline transition-colors duration-(--dur-fast) group-hover/check:stroke-primary"
        />
      )}
    </svg>
  );
}

/**
 * Task checkbox (a rounded square) with its own 40px target (48 on touch). A real checkbox role,
 * labelled by the caller with the task title.
 */
export function RoundCheckbox({
  checked,
  onToggle,
  label,
  size = 20,
  className,
}: {
  checked: boolean;
  onToggle: () => void;
  label: string;
  size?: 20 | 22;
  className?: string;
}) {
  return (
    <button
      type="button"
      role="checkbox"
      aria-checked={checked}
      aria-label={label}
      onClick={onToggle}
      data-task-check=""
      className={cx('group/check grid size-10 shrink-0 cursor-pointer place-items-center rounded-sm pointer-coarse:size-12', className)}
    >
      <CheckTile checked={checked} size={size + 2} />
    </button>
  );
}

/** AppSwitch: M3 track, unchecked = outline-variant with an outline ring. Label via aria-labelledby. */
export function Switch({ checked, onChange, labelledBy, disabled }: { checked: boolean; onChange: (next: boolean) => void; labelledBy: string; disabled?: boolean }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-labelledby={labelledBy}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={cx(
        'relative h-8 w-[52px] shrink-0 cursor-pointer rounded-pill transition-colors duration-(--dur-fast) disabled:opacity-(--opacity-disabled)',
        checked ? 'bg-primary' : 'bg-outline-variant shadow-[inset_0_0_0_2px_var(--outline)]',
      )}
    >
      <span
        className={cx(
          'absolute top-1/2 -translate-y-1/2 rounded-pill transition-[left,width,height] duration-(--dur-fast) ease-(--ease-spatial) motion-reduce:transition-none',
          checked ? 'left-6 size-6 bg-on-primary' : 'left-2 size-4 bg-outline',
        )}
      />
    </button>
  );
}

/** The assistant's avatar in the chat header: a flat brand tile, no gradient and no sparkle. */
export function AssistantMark() {
  return (
    <span aria-hidden="true" className="grid size-8 shrink-0 place-items-center rounded-[10px] bg-primary text-on-primary">
      <ChatIcon size={20} />
    </span>
  );
}

/**
 * One sheet of paper: every section of a task screen sits on the same plate, without lines between
 * tasks. `joined` = it continues the "Add a task" row above it (InlineAddTask).
 */
export function Sheet({ children, joined }: { children: ReactNode; joined?: boolean }) {
  return (
    <div className={cx('flex flex-col gap-2 border border-outline-variant bg-surface-card py-2', joined ? 'rounded-b-lg border-t-0' : 'rounded-lg')}>{children}</div>
  );
}

/** Task rows on a Sheet. */
export function TaskList({ children, label }: { children: ReactNode; label?: string }) {
  return (
    <ul aria-label={label} className="m-0 list-none p-0">
      {children}
    </ul>
  );
}

/** One grouped plate for rows that are not tasks: hairline, dividers between rows. */
export function GroupPlate({ children, label, className }: { children: ReactNode; label?: string; className?: string }) {
  return (
    <ul
      aria-label={label}
      className={cx(
        'm-0 list-none overflow-hidden rounded-group border border-outline-variant bg-surface-card p-0 [&>li+li]:border-t [&>li+li]:border-outline-variant',
        className,
      )}
    >
      {children}
    </ul>
  );
}

/** The count beside a heading: plain text in the heading's colour. */
export function CountChip({ count }: { count: number }) {
  return <span className="font-normal tabular-nums">{count > 99 ? '99+' : count}</span>;
}

/** Heading of a section on a Sheet, in line with the task text column's edge. */
export function SectionHeader({ id, title, count, tone = 'neutral' }: { id: string; title: string; count: number; tone?: 'neutral' | 'error' }) {
  return (
    <h2 id={id} className={cx('mx-5 mt-3 mb-1 flex items-center gap-2 text-section', tone === 'error' ? 'text-error' : 'text-on-surface')}>
      {title}
      <CountChip count={count} />
    </h2>
  );
}

/**
 * Inline notice at the point of action (DESIGN_SPEC §7): error-container for failures, recessed
 * for plan limits. `action` is a button or link the caller provides (Retry, Upgrade…).
 */
export function InlineNotice({
  tone,
  title,
  body,
  action,
  className,
}: {
  tone: 'error' | 'limit' | 'info';
  title: string;
  body?: string;
  action?: ReactNode;
  className?: string;
}) {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={cx(
        'flex flex-wrap items-start gap-x-3 gap-y-2 rounded-md px-4 py-3',
        tone === 'error' ? 'bg-error-container text-on-error-container' : 'bg-surface-recessed text-on-surface',
        className,
      )}
    >
      <AlertIcon size={20} className={cx('mt-0.5 shrink-0', tone === 'error' ? '' : 'text-primary')} />
      <div className="min-w-0 flex-[1_1_12rem]">
        <p className="text-title-small">{title}</p>
        {body && <p className={cx('mt-0.5 text-body-medium', tone === 'error' ? '' : 'text-on-surface-variant')}>{body}</p>}
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  );
}

/** Skeleton rows on one sheet (DESIGN_SPEC §7 loading). */
export function SkeletonPlate({ rows = 3, label }: { rows?: number; label: string }) {
  return (
    <div role="status" aria-label={label} className="overflow-hidden rounded-lg border border-outline-variant bg-surface-card py-2">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="flex items-center gap-3 px-6 py-4">
          <span className="size-[18px] shrink-0 animate-pulse rounded-[5px] bg-surface-container-high motion-reduce:animate-none" />
          <span
            className="h-3.5 animate-pulse rounded-pill bg-surface-container-high motion-reduce:animate-none"
            style={{ width: `${[62, 44, 70][i % 3]}%` }}
          />
        </div>
      ))}
    </div>
  );
}

/**
 * `art` is a 560 × 420 illustration for the light theme. The icon stands in for it in the dark theme
 * and when the picture fails; `lazy` keeps the hidden picture from being fetched in dark.
 */
export function EmptyState({ icon, art, title, body, children }: { icon: ReactNode; art?: string; title: string; body?: string; children?: ReactNode }) {
  const [artFailed, setArtFailed] = useState(false);
  const showArt = art !== undefined && !artFailed;
  return (
    <div className="flex flex-col items-center px-4 py-10 text-center">
      {showArt && (
        <img src={art} alt="" width={280} height={210} loading="lazy" onError={() => setArtFailed(true)} className="-mb-2 h-auto max-w-full dark:hidden" />
      )}
      <span className={cx('text-on-surface-variant', showArt && 'hidden dark:block')}>{icon}</span>
      <h2 className="mt-6 text-title-large text-on-surface">{title}</h2>
      {body && <p className="mt-2 max-w-(--measure) text-body-medium text-balance text-on-surface-variant">{body}</p>}
      {children && <div className="mt-6 flex flex-wrap justify-center gap-3">{children}</div>}
    </div>
  );
}

type ButtonVariant = 'primary' | 'secondary' | 'outline' | 'text' | 'danger-text' | 'hero';

const VARIANTS: Record<ButtonVariant, string> = {
  primary: 'bg-primary text-on-primary enabled:hover:brightness-110 rounded-button px-5 min-h-10',
  secondary: 'bg-fill-quiet text-on-surface enabled:hover:bg-fill-quiet-strong rounded-button px-4 min-h-10',
  outline: 'bg-fill-quiet text-on-surface enabled:hover:bg-fill-quiet-strong rounded-button px-3 min-h-10',
  text: 'text-primary enabled:hover:bg-state-hover rounded-button px-3 min-h-10',
  'danger-text': 'text-error enabled:hover:bg-state-hover rounded-button px-3 min-h-10',
  // The one large call to action of a dialog.
  hero:
    'bg-primary text-on-primary enabled:hover:brightness-110 rounded-md px-6 min-h-13 text-[18px] leading-6 font-bold disabled:bg-surface-variant disabled:text-on-surface-variant',
};

export function Button({
  variant = 'secondary',
  className,
  children,
  type = 'button',
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: ButtonVariant }) {
  return (
    <button
      type={type}
      className={cx(
        'inline-flex cursor-pointer items-center justify-center gap-2 text-label-large whitespace-nowrap transition-[background-color,filter] duration-(--dur-fast) disabled:cursor-default',
        variant !== 'hero' && 'disabled:opacity-(--opacity-disabled)',
        VARIANTS[variant],
        className,
      )}
      {...rest}
    >
      {children}
    </button>
  );
}

export function IconButton({
  label,
  className,
  children,
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { label: string }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={cx(
        'grid size-10 shrink-0 cursor-pointer place-items-center rounded-sm text-on-surface-variant transition-colors duration-(--dur-fast) hover:bg-state-hover disabled:opacity-(--opacity-disabled) pointer-coarse:size-12',
        className,
      )}
      {...rest}
    >
      {children}
    </button>
  );
}

export function Spinner({ className }: { className?: string }) {
  return (
    <span
      aria-hidden="true"
      className={cx('inline-block size-[18px] animate-spin rounded-pill border-2 border-current border-r-transparent motion-reduce:animate-none', className)}
    />
  );
}
