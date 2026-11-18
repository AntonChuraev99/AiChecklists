import { useCallback } from 'react';
import { useNavigate } from '@tanstack/react-router';
import type { CreateSource } from '../../data/contract';

/**
 * Opens / closes the dialog overlays over the CURRENT view. The real location keeps the view's path
 * plus `?create=` / `?upgrade=`; the address bar shows the masked `/create?source=…` / `/upgrade`.
 */
export function useOverlays() {
  const navigate = useNavigate();

  const openCreate = useCallback(
    (source: CreateSource) =>
      navigate({
        to: '.',
        search: (prev) => ({ ...prev, create: source, upgrade: undefined }),
        mask: { to: '/create', search: { source } },
      }),
    [navigate],
  );

  const openUpgrade = useCallback(
    () =>
      navigate({
        to: '.',
        search: (prev) => ({ ...prev, upgrade: true, create: undefined }),
        mask: { to: '/upgrade' },
      }),
    [navigate],
  );

  const close = useCallback(
    () => navigate({ to: '.', search: (prev) => ({ ...prev, create: undefined, upgrade: undefined }), replace: true }),
    [navigate],
  );

  return { openCreate, openUpgrade, close };
}
