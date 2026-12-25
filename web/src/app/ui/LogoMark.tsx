/** The Gisti app icon, the same picture as the Android launcher. Decorative unless a label is given. */
export function LogoMark({ label, size = 32 }: { label?: string; size?: number }) {
  return <img src="/app-icon.webp" width={size} height={size} alt={label ?? ''} className="shrink-0 rounded-[22%]" />;
}
