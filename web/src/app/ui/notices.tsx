// Ready-made notices for the outcomes every screen meets: a plan limit (with Upgrade) and a
// command failure. Copy comes from the existing app keys wherever one fits.
import type { LimitReason, StoreError, UpgradeSource } from '../../data/contract';
import type { Messages } from '../../generated/i18n';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { Button, InlineNotice } from './primitives';

export function limitMessage(t: Messages, limit: LimitReason): { title: string; body?: string } {
  switch (limit.reason) {
    case 'free_checklist_limit':
      return { title: t.create_limit_reached_title(limit.limit), body: t.create_limit_reached_description() };
    case 'free_fill_limit':
      return { title: t.limit_fill_reached_title(), body: t.limit_fill_reached_message(limit.limit) };
    case 'free_reminder_limit':
      return { title: t.paywall_v1_compare_row_active_reminders(), body: t.reminder_paywall_locked_message(limit.limit) };
    case 'free_weekly_limit':
      return { title: t.limit_reached_title(), body: t.limit_reached_message(limit.limit) };
    case 'free_attachment_limit':
      return { title: t.web_attachments_limit(limit.limit) };
    case 'item_limit':
      return { title: t.web_item_limit(limit.limit) };
  }
}

/** The `?upgrade=` source of a plan limit (DESIGN_SPEC §6.6.1); null = the limit has no Upgrade. */
export function upgradeSourceOf(reason: LimitReason['reason']): UpgradeSource | null {
  switch (reason) {
    case 'free_checklist_limit':
      return 'limit_checklists';
    case 'free_fill_limit':
      return 'limit_fills';
    case 'free_reminder_limit':
      return 'limit_reminders';
    case 'free_weekly_limit':
      return 'limit_weekly';
    case 'free_attachment_limit':
      return 'limit_attachments';
    case 'item_limit':
      return null;
  }
}

/** Plan limit at the point of action. `item_limit` applies to every plan, so it has no Upgrade. */
export function LimitNotice({ limit, className }: { limit: LimitReason; className?: string }) {
  const t = useT();
  const { openUpgrade } = useOverlays();
  const { title, body } = limitMessage(t, limit);
  const source = upgradeSourceOf(limit.reason);
  return (
    <InlineNotice
      tone="limit"
      title={title}
      body={body}
      className={className}
      action={
        source === null ? undefined : (
          <Button variant="text" onClick={() => openUpgrade(source)}>
            {t.limit_upgrade()}
          </Button>
        )
      }
    />
  );
}

export function errorMessage(t: Messages, error: StoreError, fallback: string): string {
  return error.kind === 'offline' ? t.chat_error_offline() : fallback;
}
