// AI chat (DESIGN_SPEC §6.9, §7): header (SparkleTile · Gisti · New chat · ✕) → thread with user and
// assistant bubbles, choice cards with action chips in the bubble, feedback on the latest answer →
// out-of-credits banner → composer (context chip, attachments, credits, Enter sends). Lives in the
// shell's right slot: docked ≥ 1024, a drawer on medium, a full-screen sheet on compact.
import { Link, useNavigate } from '@tanstack/react-router';
import { useCallback, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import type { ChatChoiceDto, ChatContext, ChatMessageDto, ChatThreadDto, ChoiceOptionDto } from '../../../data/contract';
import { paletteIndex } from '../../../data/derive';
import { useConnectivity, useRetryableFlow, useSession, valueOf } from '../../data/hooks';
import { useShell } from '../../layout/ShellContext';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { cx } from '../../ui/cx';
import { AlertIcon, BellIcon, CloseIcon, FileIcon, FolderIcon, PaperclipIcon, PlusIcon, SparkleIcon } from '../../ui/icons';
import { Button, IconButton, InlineNotice, paletteDot, SkeletonPlate, SparkleTile, Spinner } from '../../ui/primitives';
import { SidePanel } from '../../ui/SidePanel';
import { useToast } from '../../ui/Toast';
import { errorMessage } from '../../ui/notices';
import { intlLocaleOf } from '../tasks/TaskRow';
import {
  bannerOf,
  batchLines,
  canStop,
  chipLabel,
  chipState,
  chipTone,
  chipsOf,
  choiceMode,
  editTarget,
  failureText,
  isSendKey,
  latestAssistantId,
  rowView,
  sendEffect,
  type BannerView,
  type ChipTone,
  type RowTone,
  type RowView,
} from './chatModel';

const ACCEPT = 'image/*,application/pdf,text/plain,text/markdown,text/csv,audio/*';

interface ErrorBubble {
  text: string;
  retry: { text: string; files: File[]; context: ChatContext | null };
}

export function ChatPanel({ open, docked, onClose }: { open: boolean; docked: boolean; onClose: () => void }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const shell = useShell();
  const online = valueOf(useConnectivity())?.online ?? true;
  const sessionFlow = useSession();
  const [thread, retryThread] = useRetryableFlow<ChatThreadDto>(() => (onValue, onError) => store.subscribeChat(onValue, onError), [store]);
  const [draft, setDraft] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [context, setContext] = useState<ChatContext | null>(null);
  const [errorBubble, setErrorBubble] = useState<ErrorBubble | null>(null);
  const [hint, setHint] = useState<string | null>(null);
  const input = useRef<HTMLTextAreaElement>(null);
  const end = useRef<HTMLDivElement>(null);
  const draftRef = useRef(draft);
  const filesRef = useRef(files);
  draftRef.current = draft;
  filesRef.current = files;

  const messages = thread.status === 'ready' ? thread.value.messages : [];
  const processing = thread.status === 'ready' && thread.value.isProcessing;
  const executing = thread.status === 'ready' ? thread.value.executingOptionId : null;
  const stoppable = thread.status === 'ready' && canStop(thread.value);
  // The banner is the session's (out-of-credits latch), not the last send's.
  const banner = bannerOf(thread.status === 'ready' ? thread.value.outOfCredits : null);

  const send = useCallback(
    async (text: string, attached: File[], ctx: ChatContext | null) => {
      setHint(null);
      setErrorBubble(null);
      // The store owns the blank / refused verdict; the composer keeps the text until it is taken.
      const result = await store.sendChatMessage(text, attached, ctx);
      const effect = sendEffect(result);
      if (effect.clear === 'all') {
        setDraft('');
        setFiles([]);
        setContext(null);
      } else if (effect.clear === 'files') {
        setFiles([]);
      } else if (text !== draftRef.current || attached !== filesRef.current) {
        // Not taken (a retry or a ⌘K ask): put it in the composer so it is not lost.
        setDraft(text);
        setFiles(attached);
        setContext(ctx);
      }
      if (effect.hint === 'blank') setHint(t.chat_choice_edit_empty_hint());
      if (effect.hint === 'not_sent') setHint(t.chat_out_of_credits_not_sent());
      if (effect.hint) input.current?.focus();
      if (effect.failure) {
        const message = failureText(t, effect.failure);
        if (message) setErrorBubble({ text: message, retry: { text, files: attached, context: ctx } });
      }
      if (!result.ok && result.reason === 'error') {
        toast.show({ message: errorMessage(t, result.error, t.chat_generic_error()), tone: 'error' });
      }
    },
    [store, t, toast],
  );

  const stop = useCallback(async () => {
    // true: the waiting plan was dropped. false: the turn is on the network, its answer still comes.
    const cancelled = await store.cancelChat();
    setHint(cancelled ? t.chat_choice_dismissed_message() : t.web_chat_answer_coming());
  }, [store, t]);

  // Requests from the shell: "Ask Gisti about this task", ⌘K "Ask Gisti: …".
  const handled = useRef(0);
  const request = shell.chatRequest;
  useEffect(() => {
    if (!open || !request || request.id === handled.current) return;
    handled.current = request.id;
    if (request.send && request.draft) {
      void send(request.draft, [], request.context ?? null);
      return;
    }
    if (request.context !== undefined) setContext(request.context);
    if (request.draft !== undefined) setDraft(request.draft);
    requestAnimationFrame(() => input.current?.focus());
  }, [open, request, send]);

  // Opening the panel puts the caret in the composer.
  useEffect(() => {
    if (!open) return;
    const frame = requestAnimationFrame(() => input.current?.focus({ preventScroll: true }));
    return () => cancelAnimationFrame(frame);
  }, [open]);

  // New turns scroll into view.
  const count = messages.length + (processing ? 1 : 0) + (errorBubble ? 1 : 0);
  useEffect(() => {
    if (open) end.current?.scrollIntoView({ block: 'end' });
  }, [open, count]);

  const header = (
    <div className="flex items-center gap-2">
      <SparkleTile size={28} round />
      <div className="min-w-0 flex-1">
        <h2 className="truncate text-title-medium text-on-surface">{t.chat_header_title()}</h2>
        <p className="truncate text-body-small text-on-surface-variant">{t.chat_header_subtitle()}</p>
      </div>
      <IconButton
        label={t.web_chat_new()}
        disabled={messages.length === 0 && !errorBubble}
        onClick={async () => {
          setErrorBubble(null);
          setHint(null);
          const result = await store.clearChat();
          if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.chat_generic_error()), tone: 'error' });
          input.current?.focus();
        }}
      >
        <PlusIcon size={20} />
      </IconButton>
    </div>
  );

  const footer = (
    <Composer
      draft={draft}
      setDraft={(v) => {
        setDraft(v);
        setHint(null);
      }}
      files={files}
      setFiles={setFiles}
      context={context}
      onClearContext={() => setContext(null)}
      inputRef={input}
      busy={processing}
      stoppable={stoppable}
      online={online}
      credits={valueOf(sessionFlow)?.aiCredits ?? null}
      hint={hint}
      banner={banner && <CreditsBanner view={banner} />}
      onSend={() => void send(draft, files, context)}
      onStop={() => void stop()}
    />
  );

  return (
    <SidePanel open={open} docked={docked} onClose={onClose} label={t.nav_chat_fab_content_description()} header={header} footer={footer} focusOnOpen={false}>
      {thread.status === 'loading' && <SkeletonPlate rows={3} label={t.web_loading()} />}
      {thread.status === 'error' && (
        <InlineNotice
          tone="error"
          title={errorMessage(t, thread.error, t.chat_history_load_error())}
          action={
            <Button variant="text" onClick={retryThread}>
              {t.chat_retry()}
            </Button>
          }
        />
      )}
      {thread.status === 'ready' && messages.length === 0 && !errorBubble && (
        <Starters
          onPick={(text) => {
            setDraft(text);
            input.current?.focus();
          }}
        />
      )}
      <ol role="log" aria-live="polite" aria-relevant="additions" aria-label={t.chat_title()} className="flex flex-col gap-3">
        {messages.map((message) => (
          <Message
            key={message.id}
            message={message}
            latest={message.id === latestAssistantId(messages)}
            executing={executing}
            onRetry={(text) => void send(text, [], null)}
          />
        ))}
        {errorBubble && (
          <li className="flex max-w-[92%] items-start gap-2 self-start rounded-lg rounded-tl-xs border border-outline-variant bg-error-container px-3 py-2.5 text-on-error-container">
            <AlertIcon size={18} className="mt-0.5 shrink-0" />
            <div className="min-w-0">
              <p className="text-body-medium">{errorBubble.text}</p>
              <Button
                variant="text"
                className="-mx-3 mt-1 text-on-error-container"
                onClick={() => void send(errorBubble.retry.text, errorBubble.retry.files, errorBubble.retry.context)}
              >
                {t.chat_retry()}
              </Button>
            </div>
          </li>
        )}
        {processing && (
          <li className="self-start rounded-lg rounded-tl-xs border border-outline-variant bg-surface-card px-4 py-3">
            <span className="sr-only">{t.chat_typing_indicator_a11y()}</span>
            <span aria-hidden="true" className="flex gap-1">
              {[0, 1, 2].map((i) => (
                <span
                  key={i}
                  className="size-1.5 animate-pulse rounded-pill bg-on-surface-variant motion-reduce:animate-none"
                  style={{ animationDelay: `${i * 160}ms` }}
                />
              ))}
            </span>
          </li>
        )}
      </ol>
      <div ref={end} />
    </SidePanel>
  );
}

// ── Empty thread ──────────────────────────────────────────────────────────────────────────────

function Starters({ onPick }: { onPick: (text: string) => void }) {
  const { t } = useLocale();
  const examples = [
    t.chat_features_example_create(),
    t.chat_features_example_add(),
    t.chat_features_example_reminder(),
    t.chat_features_example_ask(),
  ];
  return (
    <div className="mb-4 flex flex-col gap-3">
      <div>
        <p className="text-title-medium text-on-surface">{t.chat_empty_title()}</p>
        <p className="mt-1 text-body-medium text-on-surface-variant">{t.chat_empty_subtitle()}</p>
      </div>
      <ul className="overflow-hidden rounded-group border border-outline-variant bg-surface-card [&>li+li]:border-t [&>li+li]:border-outline-variant">
        {examples.map((text) => (
          <li key={text}>
            <button
              type="button"
              onClick={() => onPick(text)}
              className="flex min-h-12 w-full cursor-pointer items-center gap-3 px-4 py-2 text-left text-body-medium text-on-surface hover:bg-state-hover"
            >
              <SparkleIcon size={16} className="shrink-0 text-primary" />
              {text}
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

// ── Messages ──────────────────────────────────────────────────────────────────────────────────

function Message({
  message,
  latest,
  executing,
  onRetry,
}: {
  message: ChatMessageDto;
  latest: boolean;
  executing: string | null;
  onRetry: (text: string) => void;
}) {
  const { t } = useLocale();
  const { openUpgrade } = useOverlays();
  const session = valueOf(useSession());
  if (message.role === 'USER') {
    return (
      <li className="flex max-w-[85%] flex-col items-end gap-1.5 self-end">
        {message.attachments.length > 0 && <AttachmentChips names={message.attachments.map((a) => a.fileName)} />}
        {message.content && (
          <p className="rounded-[18px] rounded-br-xs bg-user-bubble px-3.5 py-2 text-body-large whitespace-pre-wrap text-on-user-bubble [overflow-wrap:anywhere]">
            {message.content}
          </p>
        )}
      </li>
    );
  }
  return (
    <li className="flex max-w-[92%] flex-col gap-2 self-start rounded-lg rounded-tl-xs border border-outline-variant bg-surface-card px-3.5 py-2.5 text-on-surface">
      {message.content && <p className="text-body-large whitespace-pre-wrap [overflow-wrap:anywhere]">{message.content}</p>}
      {message.attachments.length > 0 && <AttachmentChips names={message.attachments.map((a) => a.fileName)} />}
      {message.choice && <ChoiceCard message={message} executing={executing} />}
      {(message.linkedChecklistId !== null || message.retryText || (message.paywallCtaCredits !== null && !session?.isPremium)) && (
        <div className="flex flex-wrap gap-2">
          {message.linkedChecklistId !== null && (
            <Link
              to="/p/$id"
              params={{ id: String(message.linkedChecklistId) }}
              className="inline-flex min-h-9 items-center rounded-pill px-3 text-label-large text-primary shadow-[inset_0_0_0_1px_var(--outline-variant)] hover:bg-state-hover"
            >
              {t.chat_open_checklist()}
            </Link>
          )}
          {message.retryText && (
            <Button variant="outline" onClick={() => onRetry(message.retryText!)}>
              {t.chat_retry()}
            </Button>
          )}
          {message.paywallCtaCredits !== null && !session?.isPremium && (
            <Button variant="primary" onClick={() => openUpgrade('insufficient_credits')}>
              {t.chat_out_of_credits_cta_pro()}
            </Button>
          )}
        </div>
      )}
      {latest && !message.choice && <Feedback message={message} />}
    </li>
  );
}

function AttachmentChips({ names }: { names: string[] }) {
  return (
    <ul className="flex flex-wrap gap-1.5">
      {names.map((name, i) => (
        <li key={`${name}-${i}`} className="inline-flex max-w-full items-center gap-1.5 rounded-sm bg-surface-recessed px-2 py-1 text-body-small text-on-surface">
          <FileIcon size={14} className="shrink-0 text-on-surface-variant" />
          <span className="truncate">{name}</span>
        </li>
      ))}
    </ul>
  );
}

const ROW_TONE: Record<RowTone, string> = {
  primary: 'text-on-surface font-semibold',
  detail: 'text-on-surface-variant',
  accent: 'text-primary',
  danger: 'text-error',
};

const CHIP_TONE: Record<ChipTone, string> = {
  primary: 'bg-primary text-on-primary hover:brightness-110',
  default: 'text-on-surface shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover',
  danger: 'text-error shadow-[inset_0_0_0_1px_var(--error)] hover:bg-state-hover',
  add: 'bg-surface-recessed text-on-surface hover:bg-state-hover',
  ghost: 'text-on-surface-variant hover:bg-state-hover',
};

function ChoiceCard({ message, executing }: { message: ChatMessageDto; executing: string | null }) {
  const { t, locale } = useLocale();
  const store = useStore();
  const toast = useToast();
  const promptId = useId();
  const choice = message.choice!;
  const dates = { locale: intlLocaleOf(locale), now: Date.now() };
  const rows = choice.objectRows.map((row) => rowView(row, t, dates));
  const steps = batchLines(choice.batchItems, t, dates);
  const mode = choiceMode(choice);
  const locked = executing !== null;

  const choose = async (option: ChoiceOptionDto) => {
    const result = await store.chooseChatOption(message.id, option.id);
    if (result.ok || result.reason === 'cancelled') return;
    const text = result.reason === 'error' ? errorMessage(t, result.error, t.chat_apply_error()) : (failureText(t, result) ?? t.chat_apply_error());
    toast.show({ message: text, tone: 'error' });
  };

  return (
    <div role="group" aria-labelledby={promptId} className="flex flex-col gap-2 rounded-md bg-surface-recessed p-3">
      <p id={promptId} className="text-title-small text-on-surface">
        {choice.prompt}
      </p>
      {rows.length > 0 && <ObjectRows rows={rows} />}
      {steps.length > 0 && (
        <ol className="flex flex-col gap-2.5">
          {steps.map((step) => (
            <li key={step.number} className="flex min-w-0 gap-2.5">
              <span
                aria-hidden="true"
                className={cx(
                  'mt-0.5 grid size-5 shrink-0 place-items-center rounded-pill text-label-small tabular-nums',
                  step.destructive ? 'bg-error-container text-on-error-container' : 'bg-surface-card text-on-surface-variant',
                )}
              >
                {step.number}
              </span>
              <div className="flex min-w-0 flex-col gap-1">
                <p className={cx('text-body-medium [overflow-wrap:anywhere]', step.destructive ? 'text-error' : 'text-on-surface')}>{step.text}</p>
                {step.rows.length > 0 && <ObjectRows rows={step.rows} compact />}
              </div>
            </li>
          ))}
        </ol>
      )}
      {mode.memory && (
        <label className="-mx-1 flex min-h-10 cursor-pointer items-center gap-2.5 rounded-sm px-1 text-body-medium text-on-surface has-[:disabled]:cursor-default has-[:disabled]:opacity-(--opacity-disabled) pointer-coarse:min-h-12">
          <input
            type="checkbox"
            checked={choice.rememberChoice}
            disabled={locked}
            onChange={async (e) => {
              const result = await store.setRememberChoice(e.target.checked);
              if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.chat_apply_error()), tone: 'error' });
            }}
            className="size-[18px] shrink-0 cursor-pointer accent-(--primary)"
          />
          {t.chat_choice_remember()}
        </label>
      )}
      <div className="mt-1 flex flex-wrap gap-2 border-t border-outline-variant pt-3">
        {mode.editing ? (
          <EditField choice={choice} />
        ) : (
          chipsOf(choice).map((option) => {
            const state = chipState(option.id, executing);
            return (
              <button
                key={option.id}
                type="button"
                disabled={state !== 'idle'}
                aria-busy={state === 'running' || undefined}
                onClick={() => void choose(option)}
                className={cx(
                  'inline-flex min-h-9 max-w-full cursor-pointer items-center gap-1.5 rounded-pill px-3.5 text-label-large transition-opacity duration-(--dur-fast) disabled:cursor-default pointer-coarse:min-h-12',
                  CHIP_TONE[chipTone(option.role)],
                  state === 'dimmed' && 'opacity-(--opacity-disabled)',
                )}
              >
                {state === 'running' && <Spinner className="size-4" />}
                {option.role === 'Add' && state !== 'running' && <PlusIcon size={14} />}
                {option.seedId !== null && (
                  <span aria-hidden="true" className={cx('size-2 shrink-0 rounded-pill', paletteDot(paletteIndex(option.seedId)))} />
                )}
                <span className="truncate">{chipLabel(option, executing, choice, t.chat_choice_executing_default())}</span>
                {option.meta && state !== 'running' && <span className="text-label-medium opacity-80 tabular-nums">{option.meta}</span>}
              </button>
            );
          })
        )}
      </div>
    </div>
  );
}

function ObjectRows({ rows, compact = false }: { rows: RowView[]; compact?: boolean }) {
  return (
    <ul className={cx('flex flex-col gap-1', compact ? 'text-body-small' : 'text-body-medium')}>
      {rows.map((row, i) => {
        if (row.kind === 'title') return <li key={i} className={cx(compact ? 'text-body-medium' : 'text-body-large', ROW_TONE[row.tone])}>{row.text}</li>;
        if (row.kind === 'more') return <li key={i} className="pl-5 text-body-small text-on-surface-variant">{row.text}</li>;
        return (
          <li key={i} className={cx('flex min-w-0 items-start gap-2', ROW_TONE[row.tone])}>
            <RowGlyph glyph={row.glyph} />
            <span className="min-w-0 [overflow-wrap:anywhere]">{row.text}</span>
          </li>
        );
      })}
    </ul>
  );
}

/**
 * The inline edit (ChoiceAction.Edit): the field replaces the chips, the primary option relabels
 * to "Save" and confirms. The text lives in the session (`editChatChoice`); a blank Save says so.
 */
function EditField({ choice }: { choice: ChatChoiceDto }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const id = useId();
  const field = useRef<HTMLInputElement>(null);
  const [value, setValue] = useState(choice.editText ?? '');
  const [blank, setBlank] = useState(false);
  const target = editTarget(choice);

  useEffect(() => {
    field.current?.focus();
    field.current?.select();
  }, []);

  const save = async () => {
    const result = await store.confirmChatChoiceEdit();
    if (result.ok) return;
    if (result.reason === 'blank') {
      setBlank(true);
      field.current?.focus();
      return;
    }
    toast.show({ message: errorMessage(t, result.error, t.chat_apply_error()), tone: 'error' });
  };

  return (
    <div className="flex w-full flex-col gap-2">
      <label htmlFor={id} className="text-label-medium text-on-surface-variant">
        {t.chat_choice_edit_label()}
      </label>
      <input
        id={id}
        ref={field}
        value={value}
        aria-invalid={blank || undefined}
        aria-describedby={blank ? `${id}-hint` : undefined}
        onChange={(e) => {
          setValue(e.target.value);
          setBlank(false);
          void store.editChatChoice(e.target.value);
        }}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
            e.preventDefault();
            void save();
          }
        }}
        className="min-h-10 w-full rounded-sm bg-surface-card px-3 text-body-large text-on-surface shadow-[inset_0_0_0_1px_var(--outline)] outline-primary focus-visible:outline-2 aria-invalid:shadow-[inset_0_0_0_1px_var(--error)] pointer-coarse:min-h-12"
      />
      {blank && (
        <p id={`${id}-hint`} role="status" className="text-body-small text-error">
          {t.chat_choice_edit_empty_hint()}
        </p>
      )}
      {target && (
        <button
          type="button"
          onClick={() => void save()}
          className="inline-flex min-h-9 w-full cursor-pointer items-center justify-center rounded-pill bg-primary px-3.5 text-label-large text-on-primary hover:brightness-110 pointer-coarse:min-h-12"
        >
          {t.chat_choice_save()}
        </button>
      )}
    </div>
  );
}

function RowGlyph({ glyph }: { glyph: 'bullet' | 'list' | 'time' | 'file' | 'count' }) {
  const box = 'mt-0.5 grid size-4 shrink-0 place-items-center';
  if (glyph === 'time') return <BellIcon size={14} className={box} />;
  if (glyph === 'file') return <FileIcon size={14} className={box} />;
  if (glyph === 'list') return <FolderIcon size={14} className={box} />;
  return (
    <span aria-hidden="true" className={box}>
      <span className="size-1.5 rounded-pill bg-current" />
    </span>
  );
}

function Feedback({ message }: { message: ChatMessageDto }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const rate = async (rating: 'up' | 'down') => {
    const result = await store.rateChatMessage(message.id, rating);
    if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.chat_generic_error()), tone: 'error' });
    else if (rating === 'up') toast.show({ message: t.chat_thumb_up_thanks() });
  };
  const thumb = (rating: 'up' | 'down', label: string, path: ReactNode) => (
    <button
      type="button"
      aria-label={label}
      title={label}
      aria-pressed={message.feedback === rating}
      onClick={() => void rate(rating)}
      className={cx(
        'grid size-8 cursor-pointer place-items-center rounded-pill hover:bg-state-hover pointer-coarse:size-12',
        message.feedback === rating ? 'text-primary' : 'text-on-surface-variant',
      )}
    >
      <svg width="16" height="16" viewBox="0 0 24 24" fill={message.feedback === rating ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" aria-hidden="true">
        {path}
      </svg>
    </button>
  );
  return (
    <div className="-mb-1 -ml-1.5 flex gap-0.5">
      {thumb('up', t.chat_message_thumb_up(), <path d="M7 10v11H3V10h4zm0 0 4-8a3 3 0 0 1 3 3v4h5.5a2 2 0 0 1 2 2.3l-1.4 8A2 2 0 0 1 18.1 21H7" />)}
      {thumb('down', t.chat_message_thumb_down(), <path d="M17 14V3h4v11h-4zm0 0-4 8a3 3 0 0 1-3-3v-4H4.5a2 2 0 0 1-2-2.3l1.4-8A2 2 0 0 1 5.9 3H17" />)}
    </div>
  );
}

// ── Out-of-credits banner ─────────────────────────────────────────────────────────────────────

function CreditsBanner({ view }: { view: BannerView }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const navigate = useNavigate();
  const { openUpgrade } = useOverlays();
  if (view.variant === 'guest') {
    return (
      <InlineNotice
        tone="info"
        title={t.chat_out_of_credits_guest_title()}
        body={t.chat_out_of_credits_guest_body()}
        action={
          <Button
            variant="primary"
            onClick={async () => {
              const result = await store.signInWithGoogle();
              if (result.ok || result.reason === 'cancelled') return;
              if (result.reason === 'popup_blocked') toast.show({ message: t.web_upgrade_signin_popup_blocked(), tone: 'error' });
              else void navigate({ to: '/signin' });
            }}
          >
            {t.web_create_signin_cta()}
          </Button>
        }
      />
    );
  }
  if (view.variant === 'premium') {
    return (
      <InlineNotice
        tone="limit"
        title={view.low ? t.chat_out_of_credits_low_title() : t.chat_out_of_credits_premium_title()}
        body={t.credits_refill_info()}
      />
    );
  }
  return (
    <InlineNotice
      tone="limit"
      title={view.low ? t.chat_out_of_credits_low_title() : t.chat_out_of_credits_free_title()}
      body={view.cap !== null ? t.chat_out_of_credits_free_body(t.credits_display(view.cap)) : t.chat_out_of_credits_free_body_no_amount()}
      action={
        <Button variant="primary" onClick={() => openUpgrade('insufficient_credits')}>
          {t.chat_out_of_credits_cta_pro()}
        </Button>
      }
    />
  );
}

// ── Composer ──────────────────────────────────────────────────────────────────────────────────

function Composer({
  draft,
  setDraft,
  files,
  setFiles,
  context,
  onClearContext,
  inputRef,
  busy,
  stoppable,
  online,
  credits,
  hint,
  banner,
  onSend,
  onStop,
}: {
  draft: string;
  setDraft: (value: string) => void;
  files: File[];
  setFiles: (files: File[]) => void;
  context: ChatContext | null;
  onClearContext: () => void;
  inputRef: React.RefObject<HTMLTextAreaElement | null>;
  /** A turn is running: Enter does not send (the store would refuse it). */
  busy: boolean;
  /** Stop replaces Send: a turn in flight or a plan waiting for consent. */
  stoppable: boolean;
  online: boolean;
  credits: number | null;
  hint: string | null;
  banner: ReactNode;
  onSend: () => void;
  onStop: () => void;
}) {
  const { t } = useLocale();
  const fileInput = useRef<HTMLInputElement>(null);
  const reasonId = useId();
  const disabled = !online;

  return (
    <div className="flex flex-col gap-2">
      {banner}
      {context && (
        <div className="flex min-w-0 items-center gap-2 self-start rounded-pill bg-primary-container py-1 pr-1 pl-3 text-label-medium text-on-primary-container">
          <span className="truncate">{t.web_chat_context_task(context.text)}</span>
          <button
            type="button"
            aria-label={t.web_chat_context_remove()}
            onClick={onClearContext}
            className="grid size-6 shrink-0 cursor-pointer place-items-center rounded-pill hover:bg-state-hover pointer-coarse:size-10"
          >
            <CloseIcon size={14} />
          </button>
        </div>
      )}
      {files.length > 0 && (
        <ul className="flex flex-wrap gap-1.5">
          {files.map((file, i) => (
            <li key={`${file.name}-${i}`} className="inline-flex max-w-full items-center gap-1 rounded-sm bg-surface-recessed py-0.5 pr-0.5 pl-2 text-body-small text-on-surface">
              <span className="truncate">{file.name}</span>
              <button
                type="button"
                aria-label={`${t.chat_attachment_remove()}: ${file.name}`}
                onClick={() => setFiles(files.filter((_, j) => j !== i))}
                className="grid size-6 shrink-0 cursor-pointer place-items-center rounded-pill hover:bg-state-hover pointer-coarse:size-10"
              >
                <CloseIcon size={12} />
              </button>
            </li>
          ))}
        </ul>
      )}
      <div
        className={cx(
          'flex items-end gap-1 rounded-[24px] bg-surface-recessed p-1 outline-primary has-[textarea:focus-visible]:outline-2',
          disabled && 'opacity-(--opacity-disabled)',
        )}
      >
        <IconButton label={t.chat_attach_file_action()} disabled={disabled} onClick={() => fileInput.current?.click()} className="rounded-pill">
          <PaperclipIcon size={20} />
        </IconButton>
        <input
          ref={fileInput}
          type="file"
          multiple
          accept={ACCEPT}
          hidden
          onChange={(e) => {
            const picked = Array.from(e.target.files ?? []);
            if (picked.length) setFiles([...files, ...picked]);
            e.target.value = '';
          }}
        />
        <textarea
          ref={inputRef}
          rows={1}
          value={draft}
          disabled={disabled}
          aria-label={t.chat_input_placeholder()}
          aria-describedby={disabled || hint ? reasonId : undefined}
          placeholder={context ? t.chat_dock_ask_about(context.text) : t.chat_input_placeholder()}
          onChange={(e) => setDraft(e.target.value)}
          onKeyDown={(e) => {
            if (isSendKey({ key: e.key, shiftKey: e.shiftKey, isComposing: e.nativeEvent.isComposing })) {
              e.preventDefault();
              if (!busy) onSend();
            }
          }}
          className="max-h-40 min-h-10 min-w-0 flex-1 resize-none bg-transparent px-1 py-2 text-body-large text-on-surface outline-none [field-sizing:content] placeholder:text-on-surface-variant"
        />
        {stoppable ? (
          <IconButton label={t.web_chat_stop()} onClick={onStop} className="rounded-pill !bg-on-surface !text-surface hover:!bg-on-surface/90">
            <span aria-hidden="true" className="size-3 rounded-[3px] bg-current" />
          </IconButton>
        ) : (
          <IconButton label={t.chat_send_action()} disabled={disabled} onClick={onSend} className="rounded-pill !bg-primary !text-on-primary hover:brightness-110">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M12 19V5M5 12l7-7 7 7" />
            </svg>
          </IconButton>
        )}
      </div>
      <div className="flex min-h-5 items-center justify-between gap-3 px-1 text-body-small text-on-surface-variant">
        <p id={reasonId} role={hint ? 'status' : undefined} className={cx('min-w-0', hint && !disabled && 'text-error')}>
          {disabled ? t.web_chat_offline() : hint}
        </p>
        {credits !== null && (
          <span className="inline-flex shrink-0 items-center gap-1 tabular-nums">
            <SparkleIcon size={12} className="text-primary" />
            {t.credits_display(credits)}
          </span>
        )}
      </div>
    </div>
  );
}
