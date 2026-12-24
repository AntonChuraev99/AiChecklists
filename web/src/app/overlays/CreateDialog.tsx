// Create with AI (DESIGN_SPEC §6.10): six sources as a vertical tab list, the source's editor,
// destination (new checklist / Inbox), cost line, progress as an aria-live status, failures in
// place. 402 (credits) shows the out-of-credits banner with Upgrade; closing aborts the request.
import { Link, useNavigate } from '@tanstack/react-router';
import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import type { CreateDestination, CreateProgress, CreateSource } from '../../data/contract';
import { CREATE_SOURCES } from '../../data/contract';
import type { Messages } from '../../generated/i18n';
import { useLimits, useSession, valueOf } from '../data/hooks';
import { ACCEPT, acceptsFile, canAfford, classifyFailure, EMPTY_FIELDS, validateCreate, type CreateFields, type CreateProblem, type FieldError } from '../features/create/createForm';
import { useLocale } from '../providers/LocaleProvider';
import { useStore } from '../providers/StoreProvider';
import { useOverlays } from '../routing/overlays';
import { cx } from '../ui/cx';
import { FileIcon, ImageIcon, LinkIcon, MicIcon, PdfIcon, TextIcon, TrashIcon } from '../ui/icons';
import { LimitNotice } from '../ui/notices';
import { Button, InlineNotice, Spinner } from '../ui/primitives';
import { useToast } from '../ui/Toast';
import { AppDialog } from './AppDialog';

export function sourceLabel(t: Messages, source: CreateSource): string {
  switch (source) {
    case 'photo':
      return t.analyze_source_photo();
    case 'pdf':
      return t.analyze_source_pdf();
    case 'file':
      return t.analyze_source_text_file_short();
    case 'link':
      return t.analyze_source_link_short();
    case 'text':
      return t.analyze_source_text_short();
    case 'voice':
      return t.analyze_source_voice();
  }
}

function sourceHint(t: Messages, source: CreateSource): string {
  switch (source) {
    case 'photo':
      return t.web_create_hint_photo();
    case 'pdf':
      return t.web_create_hint_pdf();
    case 'file':
      return t.web_create_hint_file();
    case 'link':
      return t.web_create_hint_link();
    case 'text':
      return t.web_create_hint_text();
    case 'voice':
      return t.web_create_hint_voice();
  }
}

const SOURCE_ICON: Record<CreateSource, (p: { size?: number }) => ReactNode> = {
  photo: ImageIcon,
  pdf: PdfIcon,
  file: FileIcon,
  link: LinkIcon,
  text: TextIcon,
  voice: MicIcon,
};

function fieldErrorText(t: Messages, error: FieldError | 'file_too_large', fileName?: string): string {
  switch (error) {
    case 'empty_url':
      return t.analyze_error_empty_url();
    case 'invalid_url':
      return t.analyze_error_invalid_url();
    case 'empty_text':
      return t.analyze_error_empty_text();
    case 'no_file':
      return t.analyze_error_no_file();
    case 'no_recording':
      return t.analyze_error_no_recording();
    case 'unsupported_file':
      return fileName ? t.chat_attach_unsupported_type(fileName) : t.analyze_error_invalid_input();
    case 'file_too_large':
      return t.analyze_error_input_too_large();
  }
}

function progressText(t: Messages, step: CreateProgress): string {
  switch (step) {
    case 'uploading':
      return t.web_create_progress_uploading();
    case 'reading':
      return t.web_create_progress_reading();
    case 'building':
      return t.web_create_progress_building();
  }
}

const inputClass =
  'w-full rounded-sm border border-outline bg-surface-card px-4 text-body-large text-on-surface placeholder:text-text-faint focus-visible:border-primary aria-invalid:border-error';

export function CreateDialog({ source }: { source: CreateSource | null }) {
  const { t } = useLocale();
  const { close } = useOverlays();
  const open = source !== null;
  return (
    <AppDialog open={open} onClose={close} title={t.main_create_with_ai_action()} width="lg">
      {open && <CreateBody source={source} onClose={close} />}
    </AppDialog>
  );
}

function CreateBody({ source, onClose }: { source: CreateSource; onClose: () => void }) {
  const { t } = useLocale();
  const store = useStore();
  const toast = useToast();
  const navigate = useNavigate();
  const { openCreate, openUpgrade } = useOverlays();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  const ids = useId();
  const [fields, setFields] = useState<CreateFields>(EMPTY_FIELDS);
  const [destination, setDestination] = useState<CreateDestination['kind']>('new_checklist');
  const [fieldError, setFieldError] = useState<{ error: FieldError | 'file_too_large'; fileName?: string } | null>(null);
  const [problem, setProblem] = useState<CreateProblem | null>(null);
  const [progress, setProgress] = useState<CreateProgress | null>(null);
  const abort = useRef<AbortController | null>(null);
  const tabRefs = useRef<Partial<Record<CreateSource, HTMLButtonElement | null>>>({});

  // Closing the dialog (Esc, ✕, Cancel) stops an in-flight request.
  useEffect(() => () => abort.current?.abort(), []);
  // On compact the tabs scroll sideways: keep the chosen source in view.
  useEffect(() => {
    tabRefs.current[source]?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }, [source]);

  const cost = limits?.creditCost.createFromSource ?? 0;
  const credits = session?.aiCredits ?? 0;
  const guest = session?.kind === 'anonymous';
  const broke = session !== undefined && limits !== undefined && !guest && !canAfford(credits, cost);
  const preflight: CreateProblem | null = guest ? { kind: 'sign_in' } : broke ? { kind: 'credits', required: cost, available: credits } : null;
  const shown = problem ?? preflight;
  const running = progress !== null;

  const update = (patch: Partial<CreateFields>) => {
    setFields((f) => ({ ...f, ...patch }));
    setFieldError(null);
    setProblem(null);
  };

  const submit = async () => {
    const valid = validateCreate(source, fields);
    if (!valid.ok) {
      setFieldError({ error: valid.error });
      return;
    }
    const controller = new AbortController();
    abort.current = controller;
    setProblem(null);
    setProgress('uploading');
    const result = await store.createWithAi(valid.input, { kind: destination }, setProgress, controller.signal);
    if (controller.signal.aborted) return;
    setProgress(null);
    abort.current = null;
    if (result.ok) {
      if (destination === 'inbox') {
        onClose();
        toast.show({
          message: t.today_task_captured_message(),
          action: { label: t.today_task_captured_action(), onAction: () => void navigate({ to: '/inbox' }) },
        });
      } else {
        void navigate({ to: '/p/$id', params: { id: String(result.value) }, search: {} });
      }
      return;
    }
    const classified = classifyFailure(result);
    if (classified.kind === 'field') setFieldError({ error: classified.error });
    else setProblem(classified);
  };

  const onTabKey = (event: React.KeyboardEvent, index: number) => {
    const delta = event.key === 'ArrowDown' || event.key === 'ArrowRight' ? 1 : event.key === 'ArrowUp' || event.key === 'ArrowLeft' ? -1 : 0;
    let next: number | null = delta ? (index + delta + CREATE_SOURCES.length) % CREATE_SOURCES.length : null;
    if (event.key === 'Home') next = 0;
    if (event.key === 'End') next = CREATE_SOURCES.length - 1;
    if (next === null) return;
    event.preventDefault();
    const target = CREATE_SOURCES[next]!;
    openCreate(target);
    tabRefs.current[target]?.focus();
  };

  const errorId = `${ids}-error`;
  const fieldMessage = fieldError ? fieldErrorText(t, fieldError.error, fieldError.fileName) : null;

  return (
    <div className="flex flex-col gap-5">
      <p className="-mt-2 text-body-large text-on-surface-variant">{t.web_create_subtitle()}</p>

      <div className="grid gap-5 medium:grid-cols-[210px_minmax(0,1fr)]">
        <div
          role="tablist"
          aria-label={t.analyze_select_source_short()}
          aria-orientation="vertical"
          className="-mx-1 flex gap-1 overflow-x-auto px-1 pb-1 medium:mx-0 medium:flex-col medium:overflow-visible medium:px-0 medium:pb-0"
        >
          {CREATE_SOURCES.map((s, index) => {
            const Icon = SOURCE_ICON[s];
            const selected = s === source;
            return (
              <button
                key={s}
                ref={(el) => {
                  tabRefs.current[s] = el;
                }}
                type="button"
                role="tab"
                id={`${ids}-tab-${s}`}
                aria-selected={selected}
                aria-controls={`${ids}-panel`}
                tabIndex={selected ? 0 : -1}
                disabled={running}
                onClick={() => openCreate(s)}
                onKeyDown={(e) => onTabKey(e, index)}
                className={cx(
                  'flex shrink-0 cursor-pointer items-center gap-3 rounded-md p-2 text-left transition-colors duration-(--dur-fast) disabled:cursor-default',
                  selected ? 'bg-primary-container text-on-primary-container' : 'text-on-surface hover:bg-state-hover',
                )}
              >
                <span
                  className={cx(
                    'grid size-9 shrink-0 place-items-center rounded-sm',
                    selected ? 'bg-primary text-on-primary' : 'bg-surface-recessed text-on-surface-variant',
                  )}
                >
                  <Icon size={20} />
                </span>
                <span className="min-w-0 pr-2 medium:pr-0">
                  <span className="block text-label-large">{sourceLabel(t, s)}</span>
                  <span className={cx('hidden text-body-small medium:block', selected ? 'text-on-primary-container/80' : 'text-on-surface-variant')}>
                    {sourceHint(t, s)}
                  </span>
                </span>
              </button>
            );
          })}
        </div>

        <div role="tabpanel" id={`${ids}-panel`} aria-labelledby={`${ids}-tab-${source}`} className="flex min-w-0 flex-col gap-4">
          <SourceEditor
            source={source}
            fields={fields}
            update={update}
            disabled={running}
            invalid={fieldError !== null}
            errorId={errorId}
            onRejected={(name) => setFieldError({ error: 'unsupported_file', fileName: name })}
          />
          {fieldMessage && (
            <p id={errorId} role="alert" className="-mt-2 text-body-medium text-error">
              {fieldMessage}
            </p>
          )}

          <fieldset className="flex flex-col gap-2" disabled={running}>
            <legend className="mb-2 text-title-small text-on-surface">{t.web_create_save_to()}</legend>
            <div className="inline-flex w-fit rounded-pill bg-surface-recessed p-1">
              {(
                [
                  ['new_checklist', t.main_create_checklist_action()],
                  ['inbox', t.web_create_dest_inbox()],
                ] as const
              ).map(([value, label]) => (
                <label
                  key={value}
                  className={cx(
                    'cursor-pointer rounded-pill px-4 py-2 text-label-large has-focus-visible:outline-2 has-focus-visible:outline-focus-ring-color',
                    destination === value ? 'bg-surface-card text-on-surface shadow-[0_1px_2px_rgb(0_0_0/0.12)]' : 'text-on-surface-variant',
                  )}
                >
                  <input
                    type="radio"
                    name={`${ids}-dest`}
                    value={value}
                    checked={destination === value}
                    onChange={() => {
                      setDestination(value);
                      setProblem(null);
                    }}
                    className="sr-only"
                  />
                  {label}
                </label>
              ))}
            </div>
          </fieldset>
        </div>
      </div>

      <div aria-live="polite">
        {progress && (
          <p className="flex items-center gap-3 rounded-md bg-surface-recessed px-4 py-3 text-body-large text-on-surface">
            <Spinner className="text-primary" />
            {progressText(t, progress)}
          </p>
        )}
        {!progress && shown && (
          <ProblemNotice problem={shown} onRetry={() => void submit()} onUpgrade={() => openUpgrade('insufficient_credits')} />
        )}
      </div>

      <div className="flex flex-col gap-3 border-t border-outline-variant pt-4 medium:flex-row medium:items-center">
        <p className="min-w-0 flex-1 text-body-small text-on-surface-variant">
          {limits && session && <span className="tabular-nums">{t.web_create_cost(cost, credits)}</span>}
          {limits && session && ' · '}
          <Link to="/templates" search={{}} className="text-primary hover:underline">
            {t.web_create_template_instead()}
          </Link>
        </p>
        <div className="flex justify-end gap-2">
          <Button
            variant="text"
            onClick={() => {
              abort.current?.abort();
              onClose();
            }}
          >
            {t.cancel()}
          </Button>
          <Button variant="hero" disabled={running || preflight !== null} onClick={() => void submit()}>
            {running && <Spinner />}
            {t.main_empty_cta()}
          </Button>
        </div>
      </div>
    </div>
  );
}

function ProblemNotice({ problem, onRetry, onUpgrade }: { problem: CreateProblem; onRetry: () => void; onUpgrade: () => void }) {
  const { t } = useLocale();
  const navigate = useNavigate();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  switch (problem.kind) {
    case 'credits':
      return (
        <InlineNotice
          tone="limit"
          title={session?.isPremium ? t.chat_out_of_credits_premium_title() : t.chat_out_of_credits_free_title()}
          body={
            session?.isPremium
              ? undefined
              : limits?.premiumDailyCreditsCap != null
                ? t.chat_out_of_credits_free_body(t.credits_display(limits.premiumDailyCreditsCap))
                : t.chat_out_of_credits_free_body_no_amount()
          }
          action={
            session?.isPremium ? undefined : (
              <Button variant="primary" onClick={onUpgrade}>
                {t.chat_out_of_credits_cta_pro()}
              </Button>
            )
          }
        />
      );
    case 'sign_in':
      return (
        <InlineNotice
          tone="info"
          title={t.chat_out_of_credits_guest_title()}
          body={t.chat_out_of_credits_guest_body()}
          action={
            <Button variant="primary" onClick={() => void navigate({ to: '/signin', search: {} })}>
              {t.web_create_signin_cta()}
            </Button>
          }
        />
      );
    case 'limit':
      return <LimitNotice limit={{ ok: false, reason: problem.reason, limit: problem.limit }} />;
    case 'nothing_found':
      return <InlineNotice tone="error" title={t.analyze_failed_title()} body={t.analyze_error_nothing_found()} />;
    case 'offline':
    case 'server':
      return (
        <InlineNotice
          tone="error"
          title={t.analyze_failed_title()}
          body={problem.kind === 'offline' ? t.analyze_error_network() : t.analyze_error_server()}
          action={
            <Button variant="text" onClick={onRetry}>
              {t.analyze_try_again()}
            </Button>
          }
        />
      );
    case 'field':
      return null;
  }
}

function SourceEditor({
  source,
  fields,
  update,
  disabled,
  invalid,
  errorId,
  onRejected,
}: {
  source: CreateSource;
  fields: CreateFields;
  update: (patch: Partial<CreateFields>) => void;
  disabled: boolean;
  invalid: boolean;
  errorId: string;
  onRejected: (fileName: string) => void;
}) {
  const { t } = useLocale();
  const id = useId();
  const describedBy = invalid ? errorId : undefined;
  switch (source) {
    case 'link':
      return (
        <>
          <div className="flex flex-col gap-1.5">
            <label htmlFor={`${id}-url`} className="text-title-small text-on-surface">
              {t.analyze_url_label()}
            </label>
            <input
              id={`${id}-url`}
              type="url"
              inputMode="url"
              autoFocus
              disabled={disabled}
              value={fields.url}
              placeholder={t.analyze_url_placeholder()}
              aria-invalid={invalid}
              aria-describedby={[`${id}-help`, describedBy].filter(Boolean).join(' ')}
              onChange={(e) => update({ url: e.target.value })}
              className={cx(inputClass, 'h-12')}
            />
            <p id={`${id}-help`} className="text-body-small text-on-surface-variant">
              {t.web_create_link_help()}
            </p>
          </div>
          <div className="flex flex-col gap-1.5">
            <label htmlFor={`${id}-focus`} className="text-title-small text-on-surface">
              {t.web_create_focus_label()} <span className="font-normal text-on-surface-variant">{t.web_optional()}</span>
            </label>
            <textarea
              id={`${id}-focus`}
              rows={2}
              disabled={disabled}
              value={fields.focus}
              placeholder={t.web_create_focus_placeholder()}
              onChange={(e) => update({ focus: e.target.value })}
              className={cx(inputClass, 'resize-y py-3')}
            />
          </div>
        </>
      );
    case 'text':
      return (
        <div className="flex flex-col gap-1.5">
          <label htmlFor={`${id}-text`} className="text-title-small text-on-surface">
            {t.analyze_text_label()}
          </label>
          <textarea
            id={`${id}-text`}
            rows={7}
            autoFocus
            disabled={disabled}
            value={fields.text}
            placeholder={t.analyze_text_placeholder()}
            aria-invalid={invalid}
            aria-describedby={describedBy}
            onChange={(e) => update({ text: e.target.value })}
            className={cx(inputClass, 'min-h-40 resize-y py-3')}
          />
        </div>
      );
    case 'voice':
      return <VoiceRecorder audio={fields.audio} onAudio={(audio) => update({ audio })} disabled={disabled} />;
    case 'photo':
    case 'pdf':
    case 'file': {
      const files = source === 'photo' ? fields.photos : [source === 'pdf' ? fields.pdf : fields.file].filter((f): f is File => f !== null);
      const set = (picked: File[]) => {
        const rejected = picked.find((f) => !acceptsFile(source, f));
        if (rejected) {
          onRejected(rejected.name);
          return;
        }
        if (source === 'photo') update({ photos: picked });
        else if (source === 'pdf') update({ pdf: picked[0] ?? null });
        else update({ file: picked[0] ?? null });
      };
      return (
        <DropZone
          accept={ACCEPT[source]}
          multiple={source === 'photo'}
          disabled={disabled}
          invalid={invalid}
          describedBy={describedBy}
          buttonLabel={source === 'photo' ? t.analyze_select_photo() : source === 'pdf' ? t.analyze_select_pdf() : t.analyze_select_file()}
          files={files}
          onFiles={set}
          onClear={() => update(source === 'photo' ? { photos: [] } : source === 'pdf' ? { pdf: null } : { file: null })}
        />
      );
    }
  }
}

function DropZone({
  accept,
  multiple,
  disabled,
  invalid,
  describedBy,
  buttonLabel,
  files,
  onFiles,
  onClear,
}: {
  accept: string;
  multiple: boolean;
  disabled: boolean;
  invalid: boolean;
  describedBy?: string;
  buttonLabel: string;
  files: File[];
  onFiles: (files: File[]) => void;
  onClear: () => void;
}) {
  const { t } = useLocale();
  const input = useRef<HTMLInputElement>(null);
  const [over, setOver] = useState(false);
  return (
    <div
      onDragOver={(e) => {
        if (disabled) return;
        e.preventDefault();
        setOver(true);
      }}
      onDragLeave={() => setOver(false)}
      onDrop={(e) => {
        e.preventDefault();
        setOver(false);
        if (!disabled) onFiles(Array.from(e.dataTransfer.files));
      }}
      className={cx(
        'flex min-h-44 flex-col items-center justify-center gap-3 rounded-md border-[1.5px] border-dashed p-5 text-center transition-colors duration-(--dur-fast)',
        over ? 'border-primary bg-state-selected' : invalid ? 'border-error' : 'border-outline',
      )}
    >
      {files.length === 0 ? (
        <p className="text-body-medium text-on-surface-variant">{t.web_create_drop()}</p>
      ) : (
        <ul className="flex w-full flex-col gap-1">
          {files.map((f) => (
            <li key={f.name + f.size} className="flex items-center gap-2 rounded-sm bg-surface-recessed px-3 py-2 text-left text-body-medium text-on-surface">
              <FileIcon size={18} className="shrink-0 text-on-surface-variant" />
              <span className="min-w-0 flex-1 truncate">{f.name}</span>
            </li>
          ))}
          {files.length > 1 && <li className="text-body-small text-on-surface-variant">{t.web_create_selected(files.length)}</li>}
        </ul>
      )}
      <div className="flex flex-wrap justify-center gap-2">
        <Button variant="secondary" disabled={disabled} aria-describedby={describedBy} onClick={() => input.current?.click()}>
          {buttonLabel}
        </Button>
        {files.length > 0 && (
          <Button variant="text" disabled={disabled} onClick={onClear}>
            {t.attachment_remove_button()}
          </Button>
        )}
      </div>
      <input
        ref={input}
        type="file"
        hidden
        accept={accept}
        multiple={multiple}
        onChange={(e) => {
          const picked = Array.from(e.target.files ?? []);
          e.target.value = '';
          if (picked.length) onFiles(picked);
        }}
      />
    </div>
  );
}

type RecorderState = { kind: 'idle' } | { kind: 'recording'; recorder: MediaRecorder } | { kind: 'error'; message: string };

function VoiceRecorder({ audio, onAudio, disabled }: { audio: Blob | null; onAudio: (audio: Blob | null) => void; disabled: boolean }) {
  const { t } = useLocale();
  const [state, setState] = useState<RecorderState>({ kind: 'idle' });
  const url = useRef<string | null>(null);
  const [src, setSrc] = useState<string | null>(null);

  useEffect(() => {
    if (url.current) URL.revokeObjectURL(url.current);
    url.current = audio ? URL.createObjectURL(audio) : null;
    setSrc(url.current);
  }, [audio]);
  useEffect(
    () => () => {
      if (url.current) URL.revokeObjectURL(url.current);
    },
    [],
  );
  // Leaving the tab or closing the dialog stops the microphone.
  useEffect(
    () => () => {
      if (state.kind === 'recording' && state.recorder.state !== 'inactive') state.recorder.stop();
    },
    [state],
  );

  const start = async () => {
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setState({ kind: 'error', message: t.analyze_voice_recording_failed() });
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const recorder = new MediaRecorder(stream);
      const chunks: Blob[] = [];
      recorder.ondataavailable = (e) => chunks.push(e.data);
      recorder.onstop = () => {
        stream.getTracks().forEach((track) => track.stop());
        const blob = new Blob(chunks, { type: recorder.mimeType });
        if (blob.size === 0) {
          setState({ kind: 'error', message: t.analyze_voice_too_short() });
          return;
        }
        setState({ kind: 'idle' });
        onAudio(blob);
      };
      recorder.start();
      setState({ kind: 'recording', recorder });
    } catch (error) {
      const denied = error instanceof DOMException && (error.name === 'NotAllowedError' || error.name === 'SecurityError');
      setState({ kind: 'error', message: denied ? t.analyze_voice_permission_denied_site_settings() : t.analyze_voice_recording_failed() });
    }
  };

  return (
    <div className="flex min-h-44 flex-col items-center justify-center gap-4 rounded-md bg-surface-recessed p-5 text-center">
      {state.kind === 'recording' ? (
        <>
          <p className="flex items-center gap-2 text-title-medium text-on-surface" aria-live="polite">
            <span className="size-2.5 animate-pulse rounded-pill bg-error motion-reduce:animate-none" />
            {t.analyze_voice_recording()}
          </p>
          <Button variant="primary" onClick={() => state.recorder.stop()}>
            {t.analyze_voice_stop()}
          </Button>
        </>
      ) : audio && src ? (
        <>
          <p className="text-title-medium text-on-surface">{t.analyze_voice_recorded()}</p>
          <audio controls src={src} className="w-full max-w-sm" />
          <Button variant="text" disabled={disabled} onClick={() => onAudio(null)}>
            <TrashIcon size={18} />
            {t.analyze_voice_delete()}
          </Button>
        </>
      ) : (
        <>
          <button
            type="button"
            disabled={disabled}
            onClick={() => void start()}
            className="grid size-16 cursor-pointer place-items-center rounded-pill bg-primary text-on-primary hover:brightness-110 disabled:opacity-(--opacity-disabled)"
            aria-label={t.analyze_voice_tap_to_record()}
          >
            <MicIcon size={28} />
          </button>
          <p className="text-body-medium text-on-surface-variant">{t.analyze_voice_tap_to_record()}</p>
        </>
      )}
      {state.kind === 'error' && (
        <p role="alert" className="text-body-medium text-error">
          {state.message}
        </p>
      )}
    </div>
  );
}
