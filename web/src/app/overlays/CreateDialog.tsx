import type { CreateSource } from '../../data/contract';
import { CREATE_SOURCES } from '../../data/contract';
import type { Messages } from '../../generated/i18n';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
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

/** Placeholder of the Create with AI dialog (DESIGN_SPEC §6.10): title + the chosen source. */
export function CreateDialog({ source }: { source: CreateSource | null }) {
  const t = useT();
  const { openCreate, close } = useOverlays();
  return (
    <AppDialog open={source !== null} onClose={close} title={t.main_create_with_ai_action()} width="lg">
      <div role="tablist" aria-orientation="horizontal" className="flex flex-wrap gap-2">
        {CREATE_SOURCES.map((s) => (
          <button
            key={s}
            type="button"
            role="tab"
            aria-selected={s === source}
            onClick={() => openCreate(s)}
            className="h-9 rounded-pill border border-outline px-4 text-label-large text-on-surface aria-selected:border-primary aria-selected:bg-state-selected aria-selected:text-primary"
          >
            {sourceLabel(t, s)}
          </button>
        ))}
      </div>
      <p className="text-body-large text-on-surface-variant">{t.web_placeholder_body()}</p>
    </AppDialog>
  );
}
