// Templates (DESIGN_SPEC §6.8b): search, category chips and a card grid; /templates/$slug is the
// preview with "Use Template". `?use=1` (the SEO gallery / legacy deep link) creates the list once
// on arrival through the gallery funnel, then drops the flag (and the utm params) from the URL so
// Back or a reload does not create a second copy.
import { Link, useNavigate, useParams, useSearch } from '@tanstack/react-router';
import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import type { LimitReason, StoreError, TemplateCategoryDto, TemplateDto } from '../../../data/contract';
import { PageLayout } from '../../layout/PageLayout';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { pickUtm } from '../../routing/legacyDeepLink';
import { useOverlays } from '../../routing/overlays';
import { cx } from '../../ui/cx';
import { ChevronRightIcon, CreateIcon, SearchIcon, TemplatesIcon } from '../../ui/icons';
import { LimitNotice, errorMessage } from '../../ui/notices';
import { Button, EmptyState, InlineNotice, ListAvatar, SkeletonPlate, Spinner } from '../../ui/primitives';
import { rank } from '../palette/paletteSearch';

type Catalog = { categories: TemplateCategoryDto[]; templates: TemplateDto[] };
type Load = { status: 'loading' } | { status: 'ready'; value: Catalog } | { status: 'error'; error: StoreError };

function useCatalog(): [Load, () => void] {
  const store = useStore();
  const [state, setState] = useState<Load>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let live = true;
    setState({ status: 'loading' });
    void store.getTemplates().then((result) => {
      if (!live) return;
      setState(result.ok ? { status: 'ready', value: result.value } : { status: 'error', error: result.error });
    });
    return () => {
      live = false;
    };
  }, [store, attempt]);
  return [state, () => setAttempt((n) => n + 1)];
}

export function TemplatesPage() {
  const t = useT();
  const { openCreate } = useOverlays();
  const [catalog, retry] = useCatalog();
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState<string | null>(null);

  const shown = useMemo(() => {
    if (catalog.status !== 'ready') return [];
    const pool = category
      ? catalog.value.templates.filter((tpl) => catalog.value.categories.find((c) => c.id === category)?.templateIds.includes(tpl.id))
      : catalog.value.templates;
    if (!query.trim()) return pool;
    return rank(
      pool.map((tpl) => ({ ...tpl, label: tpl.name, keywords: [tpl.description, ...tpl.items] })),
      query,
      pool.length,
    );
  }, [catalog, category, query]);

  return (
    <PageLayout wide>
      <header className="mb-5 flex flex-wrap items-end justify-between gap-x-4 gap-y-3">
        <div>
          <h1 className="text-headline-large text-on-surface">{t.templates_title()}</h1>
          <p className="mt-1 text-body-medium text-on-surface-variant">{t.templates_section_title()}</p>
        </div>
        <Button variant="secondary" onClick={() => openCreate('text')}>
          <CreateIcon size={18} />
          {t.templates_create_with_ai()}
        </Button>
      </header>

      <label className="mb-3 flex min-h-11 items-center gap-2 rounded-pill bg-surface-recessed px-4 outline-primary has-[input:focus-visible]:outline-2">
        <SearchIcon size={18} className="shrink-0 text-on-surface-variant" />
        <span className="sr-only">{t.templates_search_placeholder()}</span>
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder={t.templates_search_placeholder()}
          className="min-w-0 flex-1 bg-transparent py-2 text-body-large text-on-surface outline-none placeholder:text-on-surface-variant"
        />
      </label>

      {catalog.status === 'ready' && (
        <div role="radiogroup" aria-label={t.web_templates_categories()} className="-mx-4 mb-5 flex gap-2 overflow-x-auto px-4 pb-1 [scrollbar-width:none] medium:mx-0 medium:flex-wrap medium:overflow-visible medium:px-0">
          {[{ id: null, name: t.web_templates_all() }, ...catalog.value.categories].map((c) => (
            <button
              key={c.id ?? 'all'}
              type="button"
              role="radio"
              aria-checked={category === c.id}
              onClick={() => setCategory(c.id)}
              className={cx(
                'min-h-9 shrink-0 cursor-pointer rounded-pill px-3.5 text-label-large whitespace-nowrap pointer-coarse:min-h-11',
                category === c.id ? 'bg-primary text-on-primary' : 'text-on-surface shadow-[inset_0_0_0_1px_var(--outline-variant)] hover:bg-state-hover',
              )}
            >
              {c.name}
            </button>
          ))}
        </div>
      )}

      {catalog.status === 'loading' && <SkeletonPlate rows={4} label={t.web_loading()} />}
      {catalog.status === 'error' && (
        <InlineNotice
          tone="error"
          title={errorMessage(t, catalog.error, t.templates_empty_title())}
          action={
            <Button variant="text" onClick={retry}>
              {t.chat_retry()}
            </Button>
          }
        />
      )}
      {catalog.status === 'ready' && shown.length === 0 && (
        <EmptyState
          icon={<TemplatesIcon size={40} />}
          title={query ? t.templates_no_results() : t.templates_empty_title()}
          body={query ? t.templates_no_results_description() : t.templates_empty_description()}
        />
      )}
      {shown.length > 0 && (
        <ul className="grid grid-cols-1 gap-3 medium:grid-cols-2 wide:grid-cols-3">
          {shown.map((tpl) => (
            <li key={tpl.id}>
              <Link
                to="/templates/$slug"
                params={{ slug: tpl.id }}
                className="flex h-full gap-3 rounded-lg border border-outline-variant bg-surface-card p-4 transition-colors duration-(--dur-fast) hover:bg-state-hover"
              >
                <ListAvatar name={tpl.name} paletteIndex={tintOf(tpl.category)} size={40} />
                <span className="min-w-0 flex-1">
                  <span className="block text-title-medium break-words text-on-surface">{tpl.name}</span>
                  <span className="mt-0.5 line-clamp-2 block text-body-medium text-on-surface-variant">{tpl.description}</span>
                  <span className="mt-1.5 block text-label-medium text-on-surface-variant tabular-nums">{t.templates_item_count(tpl.items.length)}</span>
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </PageLayout>
  );
}

const PREVIEW_ITEMS = 12;

/**
 * DESIGN_SPEC §5: the template tile takes an avatar tint by category. `TemplateDto.icon` is a
 * Material Symbols name the Android app maps to a vector; the web ships no symbol font, so the
 * tile shows the template's monogram instead of printing the raw name.
 */
function tintOf(category: string): number {
  let h = 0;
  for (const ch of category) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  return h;
}

export function TemplatePage() {
  const t = useT();
  const store = useStore();
  const navigate = useNavigate();
  const { slug } = useParams({ strict: false }) as { slug: string };
  const search = useSearch({ strict: false }) as { use?: true };
  const [catalog, retry] = useCatalog();
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<ReactNode>(null);
  const [notFound, setNotFound] = useState(false);
  const autoUsed = useRef(false);
  const mounted = useRef(false);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const template = catalog.status === 'ready' ? catalog.value.templates.find((tpl) => tpl.id === slug) : undefined;

  const open = async (create: () => ReturnType<typeof store.useTemplate>) => {
    setBusy(true);
    setProblem(null);
    setNotFound(false);
    const result = await create();
    // The user left while the list was being created: it is in the sidebar, do not pull them back.
    if (!mounted.current) return;
    setBusy(false);
    if (result.ok) {
      void navigate({ to: '/p/$id', params: { id: String(result.value) } });
      return;
    }
    if (result.reason === 'error') {
      setProblem(<InlineNotice tone="error" title={errorMessage(t, result.error, t.error_create_checklist_failed())} />);
    } else if (result.reason === 'template_not_found') {
      setNotFound(true);
      setProblem(<InlineNotice tone="error" title={t.web_template_not_found()} />);
    } else {
      setProblem(<LimitNotice limit={result as LimitReason} />);
    }
  };

  // ?use=1: once per arrival (StrictMode-safe), then drop the flag so a reload does not repeat it.
  // It does not wait for the bundled catalogue: an unknown slug is an arrival too.
  useEffect(() => {
    if (!search.use || autoUsed.current) return;
    autoUsed.current = true;
    const utm = pickUtm(search);
    void navigate({ to: '/templates/$slug', params: { slug }, search: {}, replace: true });
    void open(() => store.openGalleryTemplate(slug, utm));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search.use, slug]);

  return (
    <PageLayout>
      <Link to="/templates" className="-ml-2 mb-3 inline-flex min-h-10 items-center gap-1 rounded-pill px-2 text-label-large text-primary hover:bg-state-hover">
        <ChevronRightIcon size={18} className="rotate-180" />
        {t.templates_title()}
      </Link>
      {catalog.status === 'loading' && <SkeletonPlate rows={4} label={t.web_loading()} />}
      {catalog.status === 'error' && (
        <InlineNotice
          tone="error"
          title={errorMessage(t, catalog.error, t.templates_empty_title())}
          action={
            <Button variant="text" onClick={retry}>
              {t.chat_retry()}
            </Button>
          }
        />
      )}
      {/* A gallery arrival can fail where there is no preview to show it under; "not found" is said below. */}
      {!template && !(notFound && catalog.status === 'ready') && problem}
      {catalog.status === 'ready' && !template && (
        <EmptyState icon={<TemplatesIcon size={40} />} title={t.web_template_not_found()}>
          <Button variant="secondary" onClick={() => void navigate({ to: '/templates' })}>
            {t.templates_title()}
          </Button>
        </EmptyState>
      )}
      {template && (
        <article className="flex flex-col gap-5">
          <header className="flex items-start gap-4">
            <ListAvatar name={template.name} paletteIndex={tintOf(template.category)} size={40} />
            <div className="min-w-0">
              <h1 className="text-headline-medium break-words text-on-surface">{template.name}</h1>
              <p className="mt-1 text-body-large text-on-surface-variant">{template.description}</p>
            </div>
          </header>
          <div className="flex flex-wrap items-center gap-3">
            <Button variant="primary" disabled={busy} aria-busy={busy || undefined} onClick={() => template && void open(() => store.useTemplate(template.id))}>
              {busy && <Spinner />}
              {busy ? t.template_preview_creating() : t.template_preview_create_button(template.items.length)}
            </Button>
          </div>
          {problem}
          <section aria-labelledby="tpl-items">
            <h2 id="tpl-items" className="mb-2 ml-1 text-title-small text-on-surface-variant">
              {t.templates_preview_items(template.items.length)}
            </h2>
            <ul className="overflow-hidden rounded-group border border-outline-variant bg-surface-card [&>li+li]:border-t [&>li+li]:border-outline-variant">
              {template.items.slice(0, PREVIEW_ITEMS).map((item, i) => (
                <li key={i} className="flex items-start gap-3 px-4 py-3 text-body-large text-on-surface">
                  <span aria-hidden="true" className="mt-1 size-4 shrink-0 rounded-pill border-2 border-outline" />
                  <span className="min-w-0 break-words">{item}</span>
                </li>
              ))}
            </ul>
            {template.items.length > PREVIEW_ITEMS && (
              <p className="mt-2 ml-1 text-body-small text-on-surface-variant">{t.templates_and_more(template.items.length - PREVIEW_ITEMS)}</p>
            )}
          </section>
        </article>
      )}
    </PageLayout>
  );
}
