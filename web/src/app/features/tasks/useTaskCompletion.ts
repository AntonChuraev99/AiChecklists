// Check / uncheck with Undo (DESIGN_SPEC §7, §10). Checking shows the tick at once and an Undo
// toast. When the row is going to leave the list (completed tasks hidden or separated) it holds
// 600 ms, collapses over --dur-spatial, and only then writes — so Undo inside that window is free.
// Otherwise the write goes out immediately and Undo uses the store token.
import { useCallback, useEffect, useRef, useState } from 'react';
import type { TaskDto, TaskRef, UndoToken } from '../../../data/contract';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useToast } from '../../ui/Toast';
import { errorMessage } from '../../ui/notices';

const HOLD_MS = 600;
const COLLAPSE_MS = 320;

const refOf = (task: TaskDto): TaskRef => ({ checklistId: task.checklistId, fillId: task.fillId, itemId: task.id });

function prefersReducedMotion(): boolean {
  return typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;
}

export function useTaskCompletion(leavesWhenChecked: boolean) {
  const t = useT();
  const store = useStore();
  const toast = useToast();
  /** Optimistic checked state by task id until the stream catches up. */
  const [override, setOverride] = useState<Record<string, boolean>>({});
  const [leaving, setLeaving] = useState<Record<string, true>>({});
  const pending = useRef(new Map<string, { timers: number[]; commit: () => void }>());

  const forget = useCallback((id: string) => {
    setOverride(({ [id]: _, ...rest }) => rest);
    setLeaving(({ [id]: _, ...rest }) => rest);
  }, []);

  const write = useCallback(
    async (task: TaskDto, checked: boolean): Promise<UndoToken | null> => {
      const result = await store.setTaskChecked(refOf(task), checked);
      if (result.ok) return result.value;
      forget(task.id);
      toast.show({
        message: errorMessage(t, result.error, t.inbox_task_update_failed()),
        tone: 'error',
        action: { label: t.chat_retry(), onAction: () => void write(task, checked) },
      });
      return null;
    },
    [store, toast, t, forget],
  );

  // Leaving the screen must not lose a completion that is still holding.
  useEffect(() => {
    const map = pending.current;
    return () => {
      for (const { timers, commit } of map.values()) {
        timers.forEach((id) => window.clearTimeout(id));
        commit();
      }
      map.clear();
    };
  }, []);

  const toggle = useCallback(
    (task: TaskDto) => {
      const checked = !(override[task.id] ?? task.checked);
      setOverride((o) => ({ ...o, [task.id]: checked }));
      if (!checked) {
        void write(task, false).then(() => forget(task.id));
        return;
      }

      let token: UndoToken | null = null;
      let cancelled = false;
      const commit = () => {
        pending.current.delete(task.id);
        void write(task, true).then((value) => {
          token = value;
          if (cancelled && value) void store.undo(value);
        });
      };

      if (leavesWhenChecked) {
        const reduced = prefersReducedMotion();
        const timers = [
          window.setTimeout(() => setLeaving((l) => ({ ...l, [task.id]: true })), HOLD_MS),
          window.setTimeout(commit, HOLD_MS + (reduced ? 0 : COLLAPSE_MS)),
        ];
        pending.current.set(task.id, { timers, commit });
      } else {
        commit();
      }

      toast.show({
        message: t.web_task_completed(),
        action: {
          label: t.undo(),
          onAction: () => {
            const held = pending.current.get(task.id);
            if (held) {
              held.timers.forEach((id) => window.clearTimeout(id));
              pending.current.delete(task.id);
              forget(task.id);
              return;
            }
            cancelled = true;
            if (token) void store.undo(token).then(() => forget(task.id));
            else forget(task.id);
          },
        },
      });
    },
    [override, leavesWhenChecked, write, store, toast, t, forget],
  );

  // Drop overrides the stream has caught up with.
  const settle = useCallback(
    (tasks: TaskDto[]) => {
      const stale = tasks.filter((task) => override[task.id] === task.checked && !pending.current.has(task.id));
      if (stale.length) stale.forEach((task) => forget(task.id));
    },
    [override, forget],
  );

  return {
    isChecked: (task: TaskDto) => override[task.id] ?? task.checked,
    isLeaving: (task: TaskDto) => leaving[task.id] === true,
    /** True while a check is held locally — the row must stay in its place until it collapses. */
    isHeld: (task: TaskDto) => override[task.id] === true && !task.checked,
    toggle,
    settle,
  };
}
