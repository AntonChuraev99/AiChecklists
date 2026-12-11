// "New project" name dialog shared by the sidebar, the Projects page and the ⌘K palette: creates
// the list, opens it, or shows the Free-plan limit notice in place.
import { useNavigate } from '@tanstack/react-router';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { LimitNotice, errorMessage } from '../../ui/notices';
import { InlineNotice } from '../../ui/primitives';
import { NameDialog } from './NameDialog';

export function NewProjectDialog({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated?: () => void }) {
  const t = useT();
  const store = useStore();
  const navigate = useNavigate();
  return (
    <NameDialog
      open={open}
      onClose={onClose}
      title={t.create_project_title()}
      label={t.create_project_name_placeholder()}
      submitLabel={t.create_submit()}
      emptyError={t.create_error_project_name_required()}
      onSubmit={async (name) => {
        const result = await store.createChecklist(name);
        if (result.ok) {
          onCreated?.();
          void navigate({ to: '/p/$id', params: { id: String(result.value) } });
          return { ok: true };
        }
        if (result.reason === 'error') {
          return { ok: false, notice: <InlineNotice tone="error" title={errorMessage(t, result.error, t.error_create_checklist_failed())} /> };
        }
        return { ok: false, notice: <LimitNotice limit={result} /> };
      }}
    />
  );
}
