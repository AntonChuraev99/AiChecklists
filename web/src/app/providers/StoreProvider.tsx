import { createContext, useContext, type ReactNode } from 'react';
import type { GistiStore } from '../../data/contract';

const StoreContext = createContext<GistiStore | null>(null);

/** Hands the one GistiStore to the tree. The store is created once at boot (main.tsx), not here. */
export function StoreProvider({ store, children }: { store: GistiStore; children: ReactNode }) {
  return <StoreContext.Provider value={store}>{children}</StoreContext.Provider>;
}

export function useStore(): GistiStore {
  const store = useContext(StoreContext);
  if (!store) throw new Error('useStore outside StoreProvider');
  return store;
}
