// Updates (DESIGN_SPEC §6.12): the in-code release feed grouped by version, newest first. Opening
// the page marks it seen (clears the sidebar dot). CTAs map v1 deep links to web screens; a link
// with no web screen is not shown.
import { useNavigate } from '@tanstack/react-router';
import { useEffect, useRef } from 'react';
import type { UpdatePostDto } from '../../../data/contract';
import { useUpdates } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { ExternalIcon, UpdatesIcon } from '../../ui/icons';
import { errorMessage } from '../../ui/notices';
import { Button, EmptyState, InlineNotice, SkeletonPlate } from '../../ui/primitives';
import { intlLocaleOf } from '../tasks/TaskRow';
import { updateAction } from './updateActions';

export function UpdatesPage() {
  const { t } = useLocale();
  const store = useStore();
  const updates = useUpdates();
  const marked = useRef(false);
  const ready = updates.status === 'ready';
  const unread = ready && updates.value.some((g) => g.unread);

  useEffect(() => {
    if (!unread || marked.current) return;
    marked.current = true;
    void store.markUpdatesSeen().then((result) => {
      if (!result.ok) console.warn('[Updates] markUpdatesSeen failed', result.error);
    });
  }, [unread, store]);

  return (
    <PageLayout>
      <h1 className="mb-5 text-headline-large text-on-surface">{t.update_feed_title()}</h1>
      {updates.status === 'loading' && <SkeletonPlate rows={3} label={t.web_loading()} />}
      {updates.status === 'error' && <InlineNotice tone="error" title={errorMessage(t, updates.error, t.chat_generic_error())} />}
      {ready && updates.value.length === 0 && (
        <EmptyState icon={<UpdatesIcon size={40} />} title={t.update_feed_empty_title()} body={t.update_feed_empty_description()} />
      )}
      {ready && (
        <div className="flex flex-col gap-8">
          {updates.value.map((group) => (
            <section key={group.version} aria-labelledby={`v-${group.version}`}>
              <h2 id={`v-${group.version}`} className="mb-3 ml-1 flex items-center gap-2 text-title-small text-on-surface-variant">
                {t.update_feed_version_header(group.version)}
                {group.unread && <span className="rounded-pill bg-primary px-2 text-label-small text-on-primary">{t.web_updates_new()}</span>}
              </h2>
              <ul className="flex flex-col gap-3">
                {group.posts.map((post) => (
                  <li key={post.id}>
                    <PostCard post={post} />
                  </li>
                ))}
              </ul>
            </section>
          ))}
        </div>
      )}
    </PageLayout>
  );
}

function PostCard({ post }: { post: UpdatePostDto }) {
  const { locale } = useLocale();
  const navigate = useNavigate();
  const shell = useShell();
  const { openCreate, openUpgrade } = useOverlays();
  const date = new Intl.DateTimeFormat(intlLocaleOf(locale), { month: 'long', day: 'numeric', year: 'numeric' }).format(post.publishedAtMillis);
  const actions = post.actions.map((a) => ({ label: a.label, action: updateAction(a.deepLink) })).filter((a) => a.action !== null);
  return (
    <article className="rounded-lg border border-outline-variant bg-surface-card p-4 medium:p-5">
      <h3 className="text-title-medium break-words text-on-surface">{post.title}</h3>
      <p className="mt-0.5 text-body-small text-on-surface-variant">{date}</p>
      <p className="mt-2 max-w-(--measure) text-body-medium whitespace-pre-line text-on-surface">{post.description}</p>
      {actions.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-2">
          {actions.map(({ label, action }) => {
            if (action!.kind === 'external') {
              return (
                <a
                  key={label}
                  href={action!.href}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex min-h-10 items-center gap-1.5 rounded-pill px-3 text-label-large text-primary shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover"
                >
                  {label}
                  <ExternalIcon size={16} />
                </a>
              );
            }
            const run = () => {
              const a = action!;
              if (a.kind === 'route') void navigate({ to: a.to });
              else if (a.kind === 'chat') shell.setChatOpen(true);
              else if (a.kind === 'create') openCreate(a.source);
              else if (a.kind === 'upgrade') openUpgrade('update_feed');
            };
            return (
              <Button key={label} variant="secondary" onClick={run}>
                {label}
              </Button>
            );
          })}
        </div>
      )}
    </article>
  );
}
