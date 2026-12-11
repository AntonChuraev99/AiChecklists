// InlineAddTask (DESIGN_SPEC §5/§6.7): one dashed field, Enter adds and keeps focus for the next
// task, Q focuses it from anywhere. Empty input, a plan limit or a failure are said inline.
import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import type { ChecklistId, FillId, ItemId, LimitReason } from '../../../data/contract';
import { useShell } from '../../layout/ShellContext';
import { KEY_HINT } from '../../keyboard/shortcuts';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { cx } from '../../ui/cx';
import { PlusIcon } from '../../ui/icons';
import { LimitNotice, errorMessage } from '../../ui/notices';
import { Kbd, Spinner } from '../../ui/primitives';

export function InlineAddTask({
  checklistId,
  fillId,
  folderId = null,
  onAdded,
  quickAddTarget = true,
}: {
  checklistId: ChecklistId;
  fillId: FillId | null;
  folderId?: ItemId | null;
  onAdded?: (id: ItemId) => void;
  /** Whether the Q shortcut focuses this field (one per screen). */
  quickAddTarget?: boolean;
}) {
  const t = useT();
  const store = useStore();
  const shell = useShell();
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<{ kind: 'empty' } | { kind: 'error'; message: string } | { kind: 'limit'; limit: LimitReason } | null>(null);

  const { registerQuickAdd } = shell;
  useEffect(() => {
    if (!quickAddTarget) return;
    return registerQuickAdd(() => input.current?.focus());
  }, [registerQuickAdd, quickAddTarget]);

  let message: ReactNode = null;
  if (problem?.kind === 'empty') message = <p className="text-body-medium text-error">{t.web_task_text_required()}</p>;
  if (problem?.kind === 'error') message = <p className="text-body-medium text-error">{problem.message}</p>;
  if (problem?.kind === 'limit') message = <LimitNotice limit={problem.limit} />;

  return (
    <div className="flex flex-col gap-2">
      <form
        onSubmit={async (event) => {
          event.preventDefault();
          const value = text.trim();
          if (!value) {
            setProblem({ kind: 'empty' });
            input.current?.focus();
            return;
          }
          setBusy(true);
          const result = await store.addTask({ checklistId, fillId, text: value, folderId });
          setBusy(false);
          if (result.ok) {
            setText('');
            setProblem(null);
            onAdded?.(result.value);
          } else if (result.reason === 'error') {
            setProblem({ kind: 'error', message: errorMessage(t, result.error, t.inbox_task_add_failed()) });
          } else {
            setProblem({ kind: 'limit', limit: result });
          }
          input.current?.focus();
        }}
        className={cx(
          'flex min-h-13 items-center gap-2 rounded-md border-[1.5px] border-dashed bg-surface-card/60 pr-2 pl-4 transition-colors duration-(--dur-fast) focus-within:border-solid focus-within:border-primary focus-within:bg-surface-card',
          problem?.kind === 'empty' || problem?.kind === 'error' ? 'border-error' : 'border-outline',
        )}
      >
        <PlusIcon size={20} className="shrink-0 text-primary" />
        <label htmlFor={id} className="sr-only">
          {t.inbox_quick_add_placeholder()}
        </label>
        <input
          ref={input}
          id={id}
          value={text}
          onChange={(e) => {
            setText(e.target.value);
            if (problem?.kind === 'empty' || problem?.kind === 'error') setProblem(null);
          }}
          onKeyDown={(e) => {
            if (e.key === 'Escape' && text) {
              e.preventDefault();
              setText('');
              setProblem(null);
            }
          }}
          placeholder={t.inbox_quick_add_placeholder()}
          enterKeyHint="done"
          autoComplete="off"
          aria-invalid={problem?.kind === 'empty' || problem?.kind === 'error'}
          aria-keyshortcuts={quickAddTarget ? 'Q' : undefined}
          className="h-12 min-w-0 flex-1 bg-transparent text-body-large text-on-surface outline-none placeholder:text-on-surface-variant"
        />
        {text ? (
          <button
            type="submit"
            disabled={busy}
            className="inline-flex h-9 shrink-0 cursor-pointer items-center gap-2 rounded-button bg-primary px-4 text-label-large text-on-primary"
          >
            {busy && <Spinner />}
            {t.web_add()}
          </button>
        ) : (
          quickAddTarget && <Kbd className="mr-2 hidden pointer-fine:inline">{KEY_HINT.quickAdd}</Kbd>
        )}
      </form>
      <div aria-live="polite">{message}</div>
    </div>
  );
}
