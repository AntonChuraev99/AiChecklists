import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { AppDialog } from './AppDialog';

/** Placeholder of /upgrade. D5: Android-only checkout — the real dialog is reworked with design first. */
export function UpgradeDialog({ open }: { open: boolean }) {
  const t = useT();
  const { close } = useOverlays();
  return (
    <AppDialog open={open} onClose={close} title={t.limit_upgrade()}>
      <p className="text-body-large text-on-surface-variant">{t.web_placeholder_body()}</p>
    </AppDialog>
  );
}
