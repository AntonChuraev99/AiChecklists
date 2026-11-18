import { Outlet, useSearch } from '@tanstack/react-router';
import { CreateDialog } from '../overlays/CreateDialog';
import { UpgradeDialog } from '../overlays/UpgradeDialog';

export function RootLayout() {
  const { create, upgrade } = useSearch({ strict: false });
  return (
    <>
      <Outlet />
      <CreateDialog source={create ?? null} />
      <UpgradeDialog open={upgrade === true} />
    </>
  );
}
