import { Link } from '@tanstack/react-router';
import { useT } from '../providers/LocaleProvider';

export function NotFoundPage() {
  const t = useT();
  return (
    <main id="content" className="mx-auto flex min-h-dvh w-full max-w-(--content-max) flex-col justify-center gap-3 px-4 py-10">
      <h1 className="text-headline-medium text-on-surface">{t.web_not_found_title()}</h1>
      <p className="max-w-(--measure) text-body-large text-on-surface-variant">{t.web_not_found_body()}</p>
      <p>
        <Link
          to="/inbox"
          className="inline-flex h-10 items-center rounded-button bg-primary px-5 text-label-large text-on-primary"
        >
          {t.web_not_found_action()}
        </Link>
      </p>
    </main>
  );
}
