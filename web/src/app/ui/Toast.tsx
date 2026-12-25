// Snackbar-style toasts (DESIGN_SPEC §7 Undo / Retry). One polite live region; at most three on
// screen; bottom-left on wide screens, above the bottom plate on compact. Auto-dismiss pauses while
// the pointer or focus is inside, so a keyboard user can reach Undo.
import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react';
import { cx } from './cx';
import { CloseIcon } from './icons';
import { useT } from '../providers/LocaleProvider';

export interface ToastAction {
  label: string;
  onAction: () => void;
}

export interface ToastInput {
  message: string;
  action?: ToastAction;
  tone?: 'neutral' | 'error';
  /** ms; default 6000 (WCAG 2.2.1 — long enough to reach Undo by keyboard). */
  duration?: number;
}

interface ToastItem extends ToastInput {
  id: number;
}

interface ToastApi {
  show(toast: ToastInput): number;
  dismiss(id: number): void;
}

const ToastContext = createContext<ToastApi | null>(null);

export function ToastProvider({ children }: { children: ReactNode }) {
  const t = useT();
  const [items, setItems] = useState<ToastItem[]>([]);
  const timers = useRef(new Map<number, number>());
  const nextId = useRef(1);
  const paused = useRef(false);

  const dismiss = useCallback((id: number) => {
    window.clearTimeout(timers.current.get(id));
    timers.current.delete(id);
    setItems((list) => list.filter((i) => i.id !== id));
  }, []);

  const arm = useCallback(
    (id: number, duration: number) => {
      window.clearTimeout(timers.current.get(id));
      timers.current.set(
        id,
        window.setTimeout(() => {
          if (paused.current) arm(id, 1500);
          else dismiss(id);
        }, duration),
      );
    },
    [dismiss],
  );

  const show = useCallback(
    (toast: ToastInput) => {
      const id = nextId.current++;
      setItems((list) => [...list.slice(-2), { ...toast, id }]);
      arm(id, toast.duration ?? 6000);
      return id;
    },
    [arm],
  );

  const api = useMemo(() => ({ show, dismiss }), [show, dismiss]);

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div
        aria-live="polite"
        role="status"
        className="pointer-events-none fixed inset-x-3 bottom-[calc(var(--plate-h,0px)+12px)] z-60 flex flex-col items-center gap-2 medium:inset-x-auto medium:bottom-6 medium:left-6 medium:items-start"
        onPointerEnter={() => (paused.current = true)}
        onPointerLeave={() => (paused.current = false)}
        onFocus={() => (paused.current = true)}
        onBlur={() => (paused.current = false)}
      >
        {items.map((item) => (
          <div
            key={item.id}
            className={cx(
              'pointer-events-auto flex w-full max-w-[min(560px,calc(100vw-24px))] items-center gap-2 rounded-sm py-1.5 pr-1.5 pl-4 shadow-[0_6px_24px_rgb(0_0_0/0.18)] animate-[toast-in_var(--dur-default)_var(--ease-spatial)] motion-reduce:animate-none medium:w-auto medium:min-w-80',
              item.tone === 'error' ? 'bg-error-container text-on-error-container' : 'bg-inverse-surface text-inverse-on-surface',
            )}
          >
            <p className="min-w-0 flex-1 py-1.5 text-body-medium wrap-anywhere">{item.message}</p>
            {item.action && (
              <button
                type="button"
                onClick={() => {
                  item.action!.onAction();
                  dismiss(item.id);
                }}
                className={cx(
                  'min-h-10 shrink-0 cursor-pointer rounded-button px-3 text-label-large hover:bg-state-hover',
                  item.tone === 'error' ? 'text-on-error-container' : 'text-inverse-primary',
                )}
              >
                {item.action.label}
              </button>
            )}
            <button
              type="button"
              aria-label={t.web_dialog_close()}
              onClick={() => dismiss(item.id)}
              className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill opacity-80 hover:bg-state-hover"
            >
              <CloseIcon size={18} />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastApi {
  const api = useContext(ToastContext);
  if (!api) throw new Error('useToast outside ToastProvider');
  return api;
}
