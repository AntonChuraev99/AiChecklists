// Shared classes for Base UI Menu popups (one look for Display, ⋯, fill switcher, account).
export const menuPopupClass =
  'min-w-56 max-w-[min(320px,calc(100vw-24px))] rounded-md border border-outline-variant bg-surface-floating p-1.5 text-on-surface shadow-[0_8px_28px_rgb(0_0_0/0.16)] outline-none origin-(--transform-origin) transition-[opacity,scale] duration-(--dur-fast) data-[starting-style]:scale-95 data-[starting-style]:opacity-0 data-[ending-style]:opacity-0 motion-reduce:data-[starting-style]:scale-100';

export const menuItemClass =
  'flex min-h-10 cursor-pointer items-center gap-3 rounded-sm px-3 text-body-large outline-none select-none data-[highlighted]:bg-state-hover data-[disabled]:opacity-(--opacity-disabled)';

export const menuLabelClass = 'px-3 pt-2 pb-1 text-label-medium text-on-surface-variant';

export const menuSeparatorClass = 'my-1 h-px bg-outline-variant';
