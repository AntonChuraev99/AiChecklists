/** The Gisti mark (soft checkbox in brand blue). Decorative unless a label is given. */
export function LogoMark({ label, size = 28 }: { label?: string; size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 32 32"
      role={label ? 'img' : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
      className="shrink-0"
    >
      {/* Brand asset, theme-independent: the launcher blue and a white tick in both themes. */}
      <rect x="2" y="2" width="28" height="28" rx="9" className="fill-brand-blue" />
      <path
        d="M10 16.5l4 4 8-9"
        fill="none"
        stroke="white"
        strokeWidth="3"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}
