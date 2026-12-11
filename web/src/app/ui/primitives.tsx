// Small DS pieces (bundle.css `g-*` → React): Kbd, ListAvatar, Progress, RoundCheckbox, Switch,
// SparkleTile, GroupPlate, SectionHeader, InlineNotice, Skeleton, EmptyState.
import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { cx } from './cx';
import { AlertIcon, CheckIcon, SparkleIcon } from './icons';

export function Kbd({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <kbd
      className={cx(
        'rounded-xs bg-surface-recessed px-1.5 py-0.5 font-sans text-label-small text-on-surface-variant',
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

/** GistiAvatarTile: pastel tint + monogram, palette index from the contract. */
export function ListAvatar({ name, paletteIndex, size = 24 }: { name: string; paletteIndex: number; size?: 20 | 24 | 40 }) {
  const monogram = Array.from(name.trim())[0]?.toLocaleUpperCase() ?? '';
  const box = size === 40 ? 'size-10 rounded-sm text-title-medium' : size === 24 ? 'size-6 rounded-[7px] text-label-medium' : 'size-5 rounded-[6px] text-label-small';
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

/**
 * Round checkbox with its own 40px target (48 on touch). A real checkbox role, labelled by the
 * caller with the task title.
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
      className={cx('group/check grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill pointer-coarse:size-12', className)}
    >
      <span
        className={cx(
          'grid place-items-center rounded-pill border-2 transition-colors duration-(--dur-fast)',
          size === 22 ? 'size-[22px]' : 'size-5',
          checked ? 'border-primary bg-primary text-on-primary' : 'border-outline group-hover/check:border-primary',
        )}
      >
        {checked && <CheckIcon size={size === 22 ? 14 : 13} />}
      </span>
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

/** The view's one AI-gradient element (g-sparkle + g-ai-grad). */
export function SparkleTile({ round, size = 28 }: { round?: boolean; size?: 24 | 28 | 36 }) {
  return (
    <span
      aria-hidden="true"
      className={cx(
        'grid shrink-0 place-items-center bg-linear-135 from-ai-start to-ai-end text-white',
        round ? 'rounded-pill' : 'rounded-[9px]',
        size === 36 ? 'size-9' : size === 28 ? 'size-7' : 'size-6',
      )}
    >
      <SparkleIcon size={size === 36 ? 20 : 17} />
    </span>
  );
}

/** One grouped plate (B anatomy): radius 24, hairline, inset dividers between rows. */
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

export function CountChip({ count, tone = 'neutral' }: { count: number; tone?: 'neutral' | 'error' }) {
  return (
    <span
      className={cx(
        'inline-block min-w-5 rounded-pill px-[7px] text-center text-label-medium leading-5 tabular-nums',
        tone === 'error' ? 'bg-error-container text-on-error-container' : 'bg-surface-recessed text-on-surface-variant',
      )}
    >
      {count > 99 ? '99+' : count}
    </span>
  );
}

export function SectionHeader({ id, title, count, tone = 'neutral' }: { id: string; title: string; count: number; tone?: 'neutral' | 'error' }) {
  return (
    <h2 id={id} className={cx('mb-2 ml-1 flex items-center gap-2 text-title-small', tone === 'error' ? 'text-error' : 'text-on-surface-variant')}>
      {title}
      <CountChip count={count} tone={tone} />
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

/** Skeleton rows in the plate shape (DESIGN_SPEC §7 loading). */
export function SkeletonPlate({ rows = 3, label }: { rows?: number; label: string }) {
  return (
    <div role="status" aria-label={label} className="overflow-hidden rounded-group border border-outline-variant bg-surface-card">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className={cx('flex items-center gap-3 px-4 py-4', i > 0 && 'border-t border-outline-variant')}>
          <span className="size-5 shrink-0 animate-pulse rounded-pill bg-surface-container-high motion-reduce:animate-none" />
          <span
            className="h-3.5 animate-pulse rounded-pill bg-surface-container-high motion-reduce:animate-none"
            style={{ width: `${[62, 44, 70][i % 3]}%` }}
          />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ icon, title, body, children }: { icon: ReactNode; title: string; body?: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center px-4 py-10 text-center">
      <span className="grid size-22 place-items-center rounded-pill bg-primary-container/50 text-primary">{icon}</span>
      <h2 className="mt-6 text-title-large text-on-surface">{title}</h2>
      {body && <p className="mt-2 max-w-(--measure) text-body-medium text-on-surface-variant">{body}</p>}
      {children && <div className="mt-6 flex flex-wrap justify-center gap-3">{children}</div>}
    </div>
  );
}

type ButtonVariant = 'primary' | 'secondary' | 'outline' | 'text' | 'danger-text' | 'gradient';

const VARIANTS: Record<ButtonVariant, string> = {
  primary: 'bg-primary text-on-primary hover:brightness-110 rounded-button px-5 min-h-10',
  secondary: 'text-on-surface shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover rounded-button px-4 min-h-10',
  outline: 'text-on-surface shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover rounded-pill px-3 min-h-9',
  text: 'text-primary hover:bg-state-hover rounded-pill px-3 min-h-10',
  'danger-text': 'text-error hover:bg-state-hover rounded-pill px-3 min-h-10',
  // D7: the gradient start is pinned to the primary fill and the label is 18px bold (large text).
  gradient:
    'bg-linear-135 from-ai-button-start to-ai-end text-white rounded-[18px] px-6 min-h-13 text-[18px] leading-6 font-bold disabled:bg-none disabled:bg-surface-variant disabled:text-on-surface-variant',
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
        variant !== 'gradient' && 'disabled:opacity-(--opacity-disabled)',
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
