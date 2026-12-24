// Task details (DESIGN_SPEC §6.8; owner rule: the FULL v1 ItemDetailsSheet). Field for field:
// editable title · note · "Open link" per URL in text and note · reminder (date/time, quick
// chips, remove) · repeat · importance · attachments with the free limit · move to a folder of the
// same list · move to another project · Ask Gisti · delete with Undo.
import { useCallback, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import type { ChecklistSummaryDto, FolderDto, LimitReason, TaskDto, TaskPatch, TaskRef } from '../../../data/contract';
import { useFlow } from '../../../data/useFlow';
import { useChecklists, useLimits, useSession, valueOf } from '../../data/hooks';
import { useShell } from '../../layout/ShellContext';
import {
  formatFullDateTime,
  formatRepeatRule,
  fromLocalInputValue,
  presetOf,
  quickReminder,
  repeatRuleOf,
  REPEAT_PRESETS,
  toLocalInputValue,
  type RepeatPreset,
} from '../../lib/dates';
import { displayDomain, extractUrls } from '../../lib/links';
import { useNow } from '../../lib/useNow';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { cx } from '../../ui/cx';
import { BellIcon, ChatIcon, ExternalIcon, FileIcon, ImageIcon, PaperclipIcon, PlusIcon, RepeatIcon, StarIcon, TrashIcon } from '../../ui/icons';
import { LimitNotice, errorMessage } from '../../ui/notices';
import { InlineNotice, ListAvatar, RoundCheckbox, SkeletonPlate, Spinner, Switch } from '../../ui/primitives';
import { SidePanel } from '../../ui/SidePanel';
import { useToast } from '../../ui/Toast';
import { intlLocaleOf } from '../tasks/TaskRow';
import type { Messages } from '../../../generated/i18n';
import { paletteIndex } from '../../../data/derive';

const refOf = (task: TaskDto): TaskRef => ({ checklistId: task.checklistId, fillId: task.fillId, itemId: task.id });

function repeatLabel(t: Messages, preset: RepeatPreset): string {
  switch (preset) {
    case 'daily':
      return t.reminder_repeat_daily();
    case 'weekdays':
      return t.reminder_repeat_weekdays();
    case 'weekly':
      return t.reminder_repeat_weekly();
    case 'biweekly':
      return t.reminder_repeat_biweekly();
    case 'monthly':
      return t.reminder_repeat_monthly();
    case 'quarterly':
      return t.reminder_repeat_quarterly();
    case 'yearly':
      return t.reminder_repeat_yearly();
  }
}

const fieldClass =
  'w-full rounded-sm border border-outline-variant bg-surface-card px-3 text-body-large text-on-surface placeholder:text-text-faint hover:border-outline focus-visible:border-primary';
const labelClass = 'text-title-small text-on-surface';

function Row({ icon, label, htmlFor, labelId, children }: { icon: ReactNode; label: string; htmlFor?: string; labelId?: string; children: ReactNode }) {
  return (
    <div className="flex min-h-14 flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2">
      <span className="text-on-surface-variant">{icon}</span>
      <label id={labelId} htmlFor={htmlFor} className="min-w-0 flex-1 text-body-large text-on-surface">
        {label}
      </label>
      {children}
    </div>
  );
}

export function TaskDetailsPanel({
  taskRef,
  docked,
  onClose,
  folders,
  onGone,
}: {
  taskRef: TaskRef | null;
  docked: boolean;
  onClose: () => void;
  /** Folders of the task's list (empty when the list has none — the folder row hides). */
  folders: FolderDto[];
  /** The task left this view (moved or deleted): close the panel. */
  onGone: () => void;
}) {
  const { t } = useLocale();
  const store = useStore();
  const refKey = taskRef ? `${taskRef.checklistId}/${taskRef.fillId}/${taskRef.itemId}` : '';
  const task = useFlow<TaskDto>(
    useCallback(
      (onValue, onError) => {
        if (!taskRef) {
          onError({ kind: 'not_found' });
          return () => {};
        }
        return store.subscribeTask(taskRef, onValue, onError);
      },
      // eslint-disable-next-line react-hooks/exhaustive-deps
      [store, refKey],
    ),
  );

  return (
    <SidePanel
      open={taskRef !== null}
      docked={docked}
      onClose={onClose}
      label={t.web_task_details_title()}
      header={
        task.status === 'ready' ? (
          <p className="flex min-w-0 items-center gap-2 text-label-large text-on-surface-variant">
            <ListAvatar name={task.value.checklistName} paletteIndex={paletteIndex(task.value.checklistId)} size={20} />
            <span className="truncate">{task.value.checklistName}</span>
          </p>
        ) : (
          <p className="text-label-large text-on-surface-variant">{t.web_task_details_title()}</p>
        )
      }
    >
      {task.status === 'loading' && <SkeletonPlate rows={4} label={t.web_loading()} />}
      {task.status === 'error' &&
        (task.error.kind === 'not_found' ? (
          <InlineNotice tone="info" title={t.web_task_not_found()} />
        ) : (
          <InlineNotice tone="error" title={errorMessageOf(t, task.error)} />
        ))}
      {task.status === 'ready' && <DetailsBody key={task.value.id} task={task.value} folders={folders} onGone={onGone} />}
    </SidePanel>
  );
}

/** Which reminder row a refusal belongs to. */
type ReminderField = 'reminder' | 'repeat';

function errorMessageOf(t: Messages, error: { kind: string }): string {
  return error.kind === 'offline' ? t.chat_error_offline() : t.inbox_task_update_failed();
}

function DetailsBody({ task, folders, onGone }: { task: TaskDto; folders: FolderDto[]; onGone: () => void }) {
  const { t, locale } = useLocale();
  const store = useStore();
  const toast = useToast();
  const shell = useShell();
  const now = useNow();
  const ids = useId();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  const lists = valueOf(useChecklists()) ?? [];
  const ref = refOf(task);
  const [limit, setLimit] = useState<{ field: ReminderField; limit: LimitReason } | null>(null);

  const patch = useCallback(
    async (p: TaskPatch, field?: ReminderField): Promise<boolean> => {
      const result = await store.updateTask(ref, p);
      if (result.ok) {
        // A reminder change that went through outdates an earlier refusal on either row.
        if (field) setLimit(null);
        return true;
      }
      if (result.reason === 'error') {
        toast.show({ message: errorMessageOf(t, result.error), tone: 'error', action: { label: t.chat_retry(), onAction: () => void patch(p, field) } });
      } else {
        // Said on the row that was used; the other reminder refusals share that place.
        setLimit({ field: field ?? 'reminder', limit: result });
      }
      return false;
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [store, toast, t, task.checklistId, task.fillId, task.id],
  );

  return (
    <div className="flex flex-col gap-5">
      <TitleEditor task={task} patch={patch} />
      <NoteEditor task={task} patch={patch} labelId={`${ids}-note`} />
      <LinkRows task={task} />

      <div className="overflow-hidden rounded-md bg-surface-recessed [&>*+*]:border-t [&>*+*]:border-outline-variant">
        <ReminderEditor
          task={task}
          now={now}
          locale={intlLocaleOf(locale)}
          patch={patch}
          limit={limit?.field === 'reminder' ? limit.limit : null}
        />
        <RepeatEditor task={task} patch={patch} limit={limit?.field === 'repeat' ? limit.limit : null} />
        <Row icon={<StarIcon size={20} filled={task.priority > 0} />} label={t.item_priority_action()} labelId={`${ids}-prio`}>
          <Switch checked={task.priority > 0} labelledBy={`${ids}-prio`} onChange={(on) => void patch({ priority: on ? 1 : 0 })} />
        </Row>
      </div>

      <Attachments task={task} isPremium={session?.isPremium ?? false} max={limits?.maxAttachmentsPerItemFree ?? 3} />

      {folders.length > 0 && <FolderPicker task={task} folders={folders} />}
      <ProjectPicker task={task} lists={lists} onGone={onGone} />

      <div className="flex flex-col gap-1 border-t border-outline-variant pt-3">
        <button
          type="button"
          onClick={() => {
            // The chat takes the one right slot: the details close, the chat opens about this task.
            onGone();
            shell.askGisti({ context: { kind: 'task', ref, text: task.text } });
          }}
          className="flex min-h-12 cursor-pointer items-center gap-3 rounded-sm px-2 text-left text-label-large text-on-surface hover:bg-state-hover"
        >
          <ChatIcon size={20} className="text-on-surface-variant" />
          {t.web_ask_about_task()}
        </button>
        <button
          type="button"
          onClick={async () => {
            const result = await store.deleteTask(ref);
            if (!result.ok) {
              toast.show({ message: errorMessage(t, result.error, t.inbox_task_delete_failed()), tone: 'error' });
              return;
            }
            onGone();
            toast.show({ message: t.inbox_task_deleted_message(), action: { label: t.undo(), onAction: () => void store.undo(result.value) } });
          }}
          className="flex min-h-12 cursor-pointer items-center gap-3 rounded-sm px-2 text-left text-label-large text-error hover:bg-state-hover"
        >
          <TrashIcon size={20} />
          {t.inbox_task_sheet_delete()}
        </button>
      </div>
    </div>
  );
}

function TitleEditor({ task, patch }: { task: TaskDto; patch: (p: TaskPatch) => Promise<boolean> }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const id = useId();
  const [draft, setDraft] = useState(task.text);
  const [empty, setEmpty] = useState(false);
  const focused = useRef(false);
  const area = useRef<HTMLTextAreaElement>(null);

  useEffect(() => {
    if (!focused.current) setDraft(task.text);
  }, [task.text]);

  // Grow with the text instead of scrolling inside a 1-line box.
  useEffect(() => {
    const el = area.current;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${el.scrollHeight}px`;
  }, [draft]);

  const commit = async () => {
    const value = draft.trim();
    if (!value) {
      setDraft(task.text);
      setEmpty(true);
      return;
    }
    setEmpty(false);
    if (value !== task.text) await patch({ text: value });
  };

  return (
    <div className="flex flex-col gap-1">
      <div className="flex items-start gap-1">
        <RoundCheckbox
          checked={task.checked}
          size={22}
          label={task.text}
          className="-ml-2"
          onToggle={async () => {
            const result = await store.setTaskChecked(refOf(task), !task.checked);
            if (!result.ok) {
              toast.show({ message: errorMessage(t, result.error, t.inbox_task_update_failed()), tone: 'error' });
              return;
            }
            if (!task.checked) {
              toast.show({ message: t.web_task_completed(), action: { label: t.undo(), onAction: () => void store.undo(result.value) } });
            }
          }}
        />
        <label htmlFor={id} className="sr-only">
          {t.detail_item_sheet_edit_text_hint()}
        </label>
        <textarea
          id={id}
          ref={area}
          rows={1}
          value={draft}
          aria-invalid={empty}
          onFocus={() => (focused.current = true)}
          onBlur={() => {
            focused.current = false;
            void commit();
          }}
          onChange={(e) => setDraft(e.target.value.replace(/\n/g, ' '))}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              e.currentTarget.blur();
            }
            if (e.key === 'Escape') {
              e.stopPropagation();
              setDraft(task.text);
              e.currentTarget.blur();
            }
          }}
          className={cx(
            'mt-1 min-w-0 flex-1 resize-none rounded-xs bg-transparent px-1 py-1 text-title-large text-on-surface outline-none focus-visible:bg-surface-card focus-visible:outline-2',
            task.checked && 'text-text-faint line-through',
          )}
        />
      </div>
      {empty && <p className="pl-10 text-body-medium text-error">{t.web_task_text_required()}</p>}
    </div>
  );
}

function NoteEditor({ task, patch, labelId }: { task: TaskDto; patch: (p: TaskPatch) => Promise<boolean>; labelId: string }) {
  const { t } = useLocale();
  const [draft, setDraft] = useState(task.note ?? '');
  const focused = useRef(false);
  useEffect(() => {
    if (!focused.current) setDraft(task.note ?? '');
  }, [task.note]);
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={labelId} className={labelClass}>
        {t.detail_item_sheet_action_note()}
      </label>
      <textarea
        id={labelId}
        value={draft}
        rows={3}
        placeholder={t.web_note_placeholder()}
        onFocus={() => (focused.current = true)}
        onChange={(e) => setDraft(e.target.value)}
        onBlur={() => {
          focused.current = false;
          const value = draft.trim() ? draft : null;
          if (value !== task.note) void patch({ note: value });
        }}
        className={cx(fieldClass, 'min-h-24 resize-y py-2.5')}
      />
    </div>
  );
}

function LinkRows({ task }: { task: TaskDto }) {
  const { t } = useLocale();
  const urls = extractUrls(task.text, task.note);
  if (urls.length === 0) return null;
  return (
    <ul className="-mt-2 flex flex-col">
      {urls.map((url) => (
        <li key={url}>
          <a
            href={url}
            target="_blank"
            rel="noopener noreferrer"
            className="flex min-h-11 items-center gap-3 rounded-sm px-2 text-label-large text-primary hover:bg-state-hover"
          >
            <ExternalIcon size={18} />
            <span>{t.detail_item_sheet_action_open_link()}</span>
            <span className="min-w-0 truncate text-body-medium text-on-surface-variant">{displayDomain(url)}</span>
          </a>
        </li>
      ))}
    </ul>
  );
}

function ReminderEditor({
  task,
  now,
  locale,
  patch,
  limit,
}: {
  task: TaskDto;
  now: number;
  locale: string;
  patch: (p: TaskPatch, field?: ReminderField) => Promise<boolean>;
  limit: LimitReason | null;
}) {
  const { t } = useLocale();
  const id = useId();
  const [past, setPast] = useState(false);
  const [draft, setDraft] = useState(task.reminderAt !== null ? toLocalInputValue(task.reminderAt) : '');
  useEffect(() => setDraft(task.reminderAt !== null ? toLocalInputValue(task.reminderAt) : ''), [task.reminderAt]);

  const set = async (at: number) => {
    if (at <= Date.now()) {
      setPast(true);
      return;
    }
    setPast(false);
    await patch({ reminderAt: at }, 'reminder');
  };

  const chip =
    'inline-flex h-8 cursor-pointer items-center rounded-pill px-3 text-label-medium text-on-surface shadow-[inset_0_0_0_1px_var(--outline-variant)] hover:bg-state-hover';

  return (
    <div className="flex flex-col gap-2 px-4 py-3">
      <div className="flex items-center gap-3">
        <BellIcon size={20} className="text-on-surface-variant" />
        <label htmlFor={id} className="flex-1 text-body-large text-on-surface">
          {t.detail_item_sheet_action_reminder()}
        </label>
        <span className={cx('text-body-medium tabular-nums', task.reminderAt !== null && task.reminderAt < now ? 'text-error' : 'text-on-surface-variant')}>
          {task.reminderAt !== null ? formatFullDateTime(task.reminderAt, { locale, now }) : t.create_setting_reminder_none()}
        </span>
      </div>
      <div className="flex flex-wrap items-center gap-2 pl-8">
        <input
          id={id}
          type="datetime-local"
          value={draft}
          aria-invalid={past}
          aria-describedby={past ? `${id}-past` : undefined}
          onChange={(e) => setDraft(e.target.value)}
          onBlur={() => {
            const at = fromLocalInputValue(draft);
            if (at !== null && at !== task.reminderAt) void set(at);
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              const at = fromLocalInputValue(draft);
              if (at !== null) void set(at);
            }
          }}
          className={cx(fieldClass, 'h-10 w-auto min-w-0 bg-surface-card text-body-medium')}
        />
        {task.reminderAt !== null && (
          <button
            type="button"
            onClick={() => {
              setPast(false);
              void patch({ reminderAt: null, repeatRule: null }, 'reminder');
            }}
            className="inline-flex h-10 cursor-pointer items-center rounded-pill px-3 text-label-large text-primary hover:bg-state-hover"
          >
            {t.reminder_remove()}
          </button>
        )}
      </div>
      <div className="flex flex-wrap gap-2 pl-8">
        <button type="button" className={chip} onClick={() => void set(quickReminder('in_one_hour', Date.now()))}>
          {t.reminder_in_one_hour()}
        </button>
        <button type="button" className={chip} onClick={() => void set(quickReminder('tomorrow_morning', Date.now()))}>
          {t.reminder_tomorrow_morning()}
        </button>
        <button type="button" className={chip} onClick={() => void set(quickReminder('tomorrow_evening', Date.now()))}>
          {t.reminder_tomorrow_evening()}
        </button>
      </div>
      {past && (
        <p id={`${id}-past`} role="alert" className="pl-8 text-body-medium text-error">
          {t.inbox_reminder_time_in_past()}
        </p>
      )}
      {limit && <LimitNotice limit={limit} />}
    </div>
  );
}

function RepeatEditor({ task, patch, limit }: { task: TaskDto; patch: (p: TaskPatch, field?: ReminderField) => Promise<boolean>; limit: LimitReason | null }) {
  const { t } = useLocale();
  const id = useId();
  const preset = presetOf(task.repeatRule);
  const value = task.repeatRule === null ? 'none' : (preset ?? 'custom');
  const noReminder = task.reminderAt === null;
  return (
    <div className="flex flex-col gap-2 px-4 py-3">
      <div className="flex flex-wrap items-center gap-3">
        <RepeatIcon size={20} className="text-on-surface-variant" />
        <label htmlFor={id} className="min-w-0 flex-1 text-body-large text-on-surface">
          {t.reminder_repeat_label()}
        </label>
        <select
          id={id}
          value={value}
          disabled={noReminder && task.repeatRule === null}
          aria-describedby={noReminder ? `${id}-hint` : undefined}
          onChange={(e) => {
            const next = e.target.value;
            if (next === 'none') void patch({ repeatRule: null }, 'repeat');
            else if (next !== 'custom') void patch({ repeatRule: repeatRuleOf(next as RepeatPreset, task.repeatRule) }, 'repeat');
          }}
          className={cx(fieldClass, 'h-10 w-auto cursor-pointer text-body-medium disabled:cursor-default disabled:opacity-(--opacity-disabled)')}
        >
          <option value="none">{t.reminder_repeat_none()}</option>
          {REPEAT_PRESETS.map((p) => (
            <option key={p} value={p}>
              {repeatLabel(t, p)}
            </option>
          ))}
          {value === 'custom' && (
            <option value="custom" disabled>
              {formatRepeatRule(task.repeatRule, t)}
            </option>
          )}
        </select>
      </div>
      {noReminder && (
        <p id={`${id}-hint`} className="pl-8 text-body-small text-on-surface-variant">
          {t.web_repeat_needs_reminder()}
        </p>
      )}
      {limit && <LimitNotice limit={limit} />}
    </div>
  );
}

function Attachments({ task, isPremium, max }: { task: TaskDto; isPremium: boolean; max: number }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [notice, setNotice] = useState<ReactNode>(null);
  const count = task.attachments.length;
  const full = !isPremium && count >= max;
  const ref = refOf(task);

  const add = async (files: File[]) => {
    setNotice(null);
    setBusy(true);
    for (const file of files) {
      const result = await store.addAttachment(ref, file);
      if (result.ok) continue;
      if (result.reason === 'error') {
        toast.show({ message: errorMessage(t, result.error, t.attachment_load_error()), tone: 'error' });
      } else if (result.reason === 'unsupported_file') {
        setNotice(<InlineNotice tone="error" title={t.chat_attach_unsupported_type(file.name)} />);
      } else {
        setNotice(<LimitNotice limit={result} />);
      }
      break;
    }
    setBusy(false);
  };

  const counter = isPremium
    ? count === 1
      ? t.detail_item_sheet_subtitle_attachment_count_one(1)
      : t.detail_item_sheet_subtitle_attachment_count_other(count)
    : t.web_attachments_counter(count, max);

  return (
    <section aria-labelledby={`${id}-title`} className="flex flex-col gap-2">
      <div className="flex items-baseline justify-between gap-3">
        <h3 id={`${id}-title`} className={labelClass}>
          {t.detail_item_sheet_action_attachments()}
        </h3>
        <span className="text-body-small text-on-surface-variant tabular-nums">{counter}</span>
      </div>
      <div
        onDragOver={(e) => {
          if (full) return;
          e.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragging(false);
          if (full) {
            setNotice(<LimitNotice limit={{ ok: false, reason: 'free_attachment_limit', limit: max }} />);
            return;
          }
          void add(Array.from(e.dataTransfer.files));
        }}
        className={cx(
          'flex flex-wrap gap-2 rounded-md p-2 transition-colors duration-(--dur-fast)',
          dragging ? 'bg-state-selected outline-2 outline-dashed outline-primary' : 'bg-transparent',
        )}
      >
        {task.attachments.map((a) => (
          <div key={a.id} className="group relative size-18 overflow-hidden rounded-sm border border-outline-variant bg-surface-card">
            {a.previewUrl ? (
              <a href={a.previewUrl} target="_blank" rel="noopener noreferrer" aria-label={t.web_attachment_open(a.fileName)} className="block size-full">
                {a.isImage ? <img src={a.previewUrl} alt="" className="size-full object-cover" /> : <FileTile name={a.fileName} />}
              </a>
            ) : (
              <span title={a.fileName} className="block size-full">
                {a.isImage ? <ImageTile name={a.fileName} /> : <FileTile name={a.fileName} />}
              </span>
            )}
            <button
              type="button"
              aria-label={`${t.attachment_remove_button()} · ${a.fileName}`}
              onClick={async () => {
                const result = await store.removeAttachment(ref, a.id);
                if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.inbox_task_update_failed()), tone: 'error' });
                else toast.show({ message: t.attachment_deleted_snackbar() });
              }}
              className="absolute top-1 right-1 grid size-7 cursor-pointer place-items-center rounded-pill bg-inverse-surface/80 text-inverse-on-surface opacity-0 transition-opacity group-focus-within:opacity-100 group-hover:opacity-100 pointer-coarse:opacity-100"
            >
              <TrashIcon size={14} />
            </button>
          </div>
        ))}
        {!full && (
          <button
            type="button"
            onClick={() => input.current?.click()}
            disabled={busy}
            className="grid size-18 cursor-pointer place-items-center rounded-sm border-[1.5px] border-dashed border-outline text-on-surface-variant hover:bg-state-hover"
          >
            <span className="flex flex-col items-center gap-1 text-label-small">
              {busy ? <Spinner /> : <PlusIcon size={20} />}
              {t.attachment_add_file_button()}
            </span>
          </button>
        )}
        <input
          ref={input}
          type="file"
          multiple
          hidden
          onChange={(e) => {
            const files = Array.from(e.target.files ?? []);
            e.target.value = '';
            if (files.length) void add(files);
          }}
        />
      </div>
      {!full && (
        <p className="flex items-center gap-1.5 text-body-small text-on-surface-variant pointer-coarse:hidden">
          <PaperclipIcon size={13} />
          {t.web_attachments_drop()}
        </p>
      )}
      {full && !notice && <LimitNotice limit={{ ok: false, reason: 'free_attachment_limit', limit: max }} />}
      {notice}
    </section>
  );
}

function FileTile({ name }: { name: string }) {
  return (
    <span className="flex size-full flex-col items-center justify-center gap-1 p-1 text-on-surface-variant">
      <FileIcon size={22} />
      <span className="w-full truncate text-center text-[10px] leading-3">{name}</span>
    </span>
  );
}

function ImageTile({ name }: { name: string }) {
  return (
    <span className="flex size-full flex-col items-center justify-center gap-1 bg-surface-recessed p-1 text-on-surface-variant">
      <ImageIcon size={22} />
      <span className="w-full truncate text-center text-[10px] leading-3">{name}</span>
    </span>
  );
}

function FolderPicker({ task, folders }: { task: TaskDto; folders: FolderDto[] }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const id = useId();
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className={labelClass}>
        {t.folder_move()}
      </label>
      <select
        id={id}
        value={task.folderId ?? ''}
        onChange={async (e) => {
          const folderId = e.target.value || null;
          const result = await store.setTaskFolder(refOf(task), folderId);
          if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.inbox_task_move_failed()), tone: 'error' });
        }}
        className={cx(fieldClass, 'h-12 cursor-pointer')}
      >
        <option value="">{t.move_to_root()}</option>
        {folders.map((f) => (
          <option key={f.id} value={f.id}>
            {f.text}
          </option>
        ))}
      </select>
    </div>
  );
}

function ProjectPicker({ task, lists, onGone }: { task: TaskDto; lists: ChecklistSummaryDto[]; onGone: () => void }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const id = useId();
  if (lists.length === 0) return null;
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className={labelClass}>
        {t.inbox_task_sheet_move()}
      </label>
      <select
        id={id}
        value={String(task.checklistId)}
        onChange={async (e) => {
          const to = Number(e.target.value);
          const from = task.checklistId;
          const result = await store.moveTask(refOf(task), to);
          if (!result.ok) {
            toast.show({ message: errorMessage(t, result.error, t.inbox_task_move_failed()), tone: 'error' });
            return;
          }
          onGone();
          const target = lists.find((l) => l.id === to);
          toast.show({
            message: target ? t.web_task_moved_to(target.isInbox ? t.inbox_title() : target.name) : t.inbox_task_moved_message(),
            action: { label: t.undo(), onAction: () => void store.moveTask(result.value, from) },
          });
        }}
        className={cx(fieldClass, 'h-12 cursor-pointer')}
      >
        {lists.map((l) => (
          <option key={l.id} value={l.id}>
            {l.isInbox ? t.inbox_title() : l.name}
          </option>
        ))}
      </select>
    </div>
  );
}
