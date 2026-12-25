import { useCallback } from 'react';
import { useNavigate } from '@tanstack/react-router';
import type { CreateSource, UpgradeSource } from '../../data/contract';

/**
 * Opens / closes the dialog overlays over the CURRENT view. The real location keeps the view's path
 * plus `?create=` / `?upgrade=<source>`; the address bar shows the masked `/create?source=…` /
 * `/upgrade` (DESIGN_SPEC §6.6.1: the masked URL stays `/upgrade`, the source is not shown).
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
    (source: UpgradeSource) =>
      navigate({
        to: '.',
        search: (prev) => ({ ...prev, upgrade: source, create: undefined }),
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
