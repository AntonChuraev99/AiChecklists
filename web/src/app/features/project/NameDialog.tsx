// One-field dialog for "New project", "Rename" and "New fill". The command runs in the dialog, so a
// plan limit or an error stays next to the field (inline notice + Upgrade), never a silent no-op.
import { useEffect, useId, useState, type ReactNode } from 'react';
import { AppDialog } from '../../overlays/AppDialog';
import { useT } from '../../providers/LocaleProvider';
import { Button, Spinner } from '../../ui/primitives';

export type NameDialogOutcome = { ok: true } | { ok: false; notice: ReactNode };

export function NameDialog({
  open,
  onClose,
  title,
  label,
  placeholder,
  initial = '',
  submitLabel,
  emptyError,
  onSubmit,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  label: string;
  placeholder?: string;
  initial?: string;
  submitLabel: string;
  emptyError: string;
  onSubmit: (name: string) => Promise<NameDialogOutcome>;
}) {
  const t = useT();
  const id = useId();
  const [value, setValue] = useState(initial);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<ReactNode>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (open) {
      setValue(initial);
      setError(null);
      setNotice(null);
      setBusy(false);
    }
  }, [open, initial]);

  return (
    <AppDialog open={open} onClose={onClose} title={title}>
      <form
        className="flex flex-col gap-4"
        onSubmit={async (event) => {
          event.preventDefault();
          const name = value.trim();
          if (!name) {
            setError(emptyError);
            return;
          }
          setBusy(true);
          setNotice(null);
          const outcome = await onSubmit(name);
          setBusy(false);
          if (outcome.ok) onClose();
          else setNotice(outcome.notice);
        }}
      >
        <label htmlFor={id} className="text-title-small text-on-surface">
          {label}
        </label>
        <input
          id={id}
          autoFocus
          value={value}
          placeholder={placeholder}
          aria-invalid={error !== null}
          aria-describedby={error ? `${id}-error` : undefined}
          onChange={(e) => {
            setValue(e.target.value);
            setError(null);
          }}
          className="-mt-2 h-12 rounded-sm border border-outline bg-surface-card px-4 text-body-large text-on-surface placeholder:text-text-faint focus-visible:border-primary aria-invalid:border-error"
        />
        {error && (
          <p id={`${id}-error`} className="-mt-2 text-body-medium text-error">
            {error}
          </p>
        )}
        {notice}
        <div className="flex justify-end gap-2">
          <Button variant="text" onClick={onClose}>
            {t.cancel()}
          </Button>
          <Button variant="primary" type="submit" disabled={busy}>
            {busy && <Spinner />}
            {submitLabel}
          </Button>
        </div>
      </form>
    </AppDialog>
  );
}
