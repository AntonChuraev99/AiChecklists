import { useCallback, useMemo, useSyncExternalStore } from 'react';
import type { OnError, StoreError, Unsubscribe } from './contract';

/** What a screen renders from one store stream. */
export type FlowState<T> =
  | { status: 'loading' }
  | { status: 'ready'; value: T }
  | { status: 'error'; error: StoreError };

export type SubscribeFn<T> = (onValue: (value: T) => void, onError: OnError) => Unsubscribe;

const LOADING: FlowState<never> = { status: 'loading' };

/**
 * Turns a contract stream into a `useSyncExternalStore` source. The snapshot object is created only
 * when the stream emits, so `getSnapshot` returns the same reference between emissions (React
 * requires that, or it re-renders forever). Pure — tested without React.
 */
export function createFlowSource<T>(subscribe: SubscribeFn<T>) {
  let state: FlowState<T> = LOADING;
  return {
    getSnapshot: (): FlowState<T> => state,
    subscribe(notify: () => void): Unsubscribe {
      return subscribe(
        (value) => {
          state = { status: 'ready', value };
          notify();
        },
        (error) => {
          state = { status: 'error', error };
          notify();
        },
      );
    },
  };
}

/**
 * Subscribes a component to a store stream. `subscribe` must be stable for the same data
 * (wrap it in `useCallback` with the stream's arguments as deps); a new function re-subscribes and
 * starts again from `loading`.
 */
export function useFlow<T>(subscribe: SubscribeFn<T>): FlowState<T> {
  const source = useMemo(() => createFlowSource(subscribe), [subscribe]);
  const sub = useCallback((notify: () => void) => source.subscribe(notify), [source]);
  return useSyncExternalStore(sub, source.getSnapshot, source.getSnapshot);
}
