// Third-party brand marks. Brand-coloured on purpose: never tinted by the theme.
import type { ButtonHTMLAttributes } from 'react';
import { cx } from './cx';

/** Official Telegram blue — brand colour, deliberately not a theme token (TelegramLogo.kt). */
const TELEGRAM_BLUE = '#2AABEE';

/** Telegram logo, paths copied verbatim from core/designsystem TelegramLogo.kt. Decorative. */
export function TelegramLogo({ size = 24, className }: { size?: number; className?: string }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className={cx('shrink-0', className)}>
      <path d="M12,0A12,12 0,1 0,12 24A12,12 0,1 0,12 0z" fill={TELEGRAM_BLUE} />
      <path
        fill="#FFFFFF"
        d="M16.906,7.224c0.1,-0.002 0.321,0.023 0.465,0.14a0.506,0.506 0,0 1,0.171 0.325c0.016,0.093 0.036,0.306 0.02,0.472 -0.18,1.898 -0.962,6.502 -1.36,8.627 -0.168,0.9 -0.499,1.201 -0.82,1.23 -0.696,0.065 -1.225,-0.46 -1.9,-0.902 -1.056,-0.693 -1.653,-1.124 -2.678,-1.8 -1.185,-0.78 -0.417,-1.21 0.258,-1.91 0.177,-0.184 3.247,-2.977 3.307,-3.23 0.007,-0.032 0.014,-0.15 -0.056,-0.212s-0.174,-0.041 -0.249,-0.024c-0.106,0.024 -1.793,1.14 -5.061,3.345 -0.48,0.33 -0.913,0.49 -1.302,0.48 -0.428,-0.008 -1.252,-0.241 -1.865,-0.44 -0.752,-0.245 -1.349,-0.374 -1.297,-0.789 0.027,-0.216 0.325,-0.437 0.893,-0.663 3.498,-1.524 5.83,-2.529 6.998,-3.014 3.332,-1.386 4.025,-1.627 4.476,-1.635z"
      />
    </svg>
  );
}

/** The multicolour Google "G" (Google Identity branding guidelines). Decorative. */
function GoogleG({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" aria-hidden="true" className="shrink-0">
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  );
}

/**
 * Google sign-in button per developers.google.com/identity/branding-guidelines: the standard
 * "Sign in with Google" button — the G mark on white (light) / #131314 (dark), 1px border, pill
 * shape, Roboto-like medium label. Never a home-made "Continue with Google" variant (DESIGN_SPEC §5).
 */
export function GoogleSignInButton({
  label,
  busy,
  className,
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { label: string; busy?: boolean }) {
  return (
    <button
      type="button"
      aria-busy={busy || undefined}
      className={cx(
        'inline-flex h-12 cursor-pointer items-center gap-3 rounded-pill border border-[#747775] bg-[#FFFFFF] px-4 text-[14px] leading-5 font-medium text-[#1F1F1F] transition-[background-color] duration-(--dur-fast) hover:bg-[#F2F2F2] disabled:cursor-default disabled:opacity-(--opacity-disabled)',
        'dark:border-[#8E918F] dark:bg-[#131314] dark:text-[#E3E3E3] dark:hover:bg-[#202124]',
        className,
      )}
      {...rest}
    >
      <GoogleG size={20} />
      <span>{label}</span>
    </button>
  );
}
