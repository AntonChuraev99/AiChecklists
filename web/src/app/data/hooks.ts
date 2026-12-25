// Store streams the shell and several screens share. Each hook keeps its subscribe function stable
// (useFlow re-subscribes on a new function), and `retry()` re-subscribes on purpose.
import { useCallback, useState } from 'react';
import type {
  ChecklistSummaryDto,
  ConnectivityDto,
  LimitsDto,
  SessionDto,
  SettingsDto,
  TelegramLinkDto,
  UpdateGroupDto,
  UsageDto,
} from '../../data/contract';
import { useFlow, type FlowState, type SubscribeFn } from '../../data/useFlow';
import { useStore } from '../providers/StoreProvider';

/** A stream plus `retry`, which drops the subscription and opens a new one (Retry buttons). */
export function useRetryableFlow<T>(make: (attempt: number) => SubscribeFn<T>, deps: unknown[]): [FlowState<T>, () => void] {
  const [attempt, setAttempt] = useState(0);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const subscribe = useCallback(make(attempt), [attempt, ...deps]);
  const state = useFlow(subscribe);
  return [state, useCallback(() => setAttempt((n) => n + 1), [])];
}

export function useSession(): FlowState<SessionDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: SessionDto) => void, e) => store.subscribeSession(v, e), [store]));
}

export function useLimits(): FlowState<LimitsDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: LimitsDto) => void, e) => store.subscribeLimits(v, e), [store]));
}

export function useUsage(): FlowState<UsageDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: UsageDto) => void, e) => store.subscribeUsage(v, e), [store]));
}

export function useChecklists(): FlowState<ChecklistSummaryDto[]> {
  const store = useStore();
  return useFlow(useCallback((v: (s: ChecklistSummaryDto[]) => void, e) => store.subscribeChecklists(v, e), [store]));
}

export function useSettings(): FlowState<SettingsDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: SettingsDto) => void, e) => store.subscribeSettings(v, e), [store]));
}

export function useConnectivity(): FlowState<ConnectivityDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: ConnectivityDto) => void, e) => store.subscribeConnectivity(v, e), [store]));
}

export function useUpdates(): FlowState<UpdateGroupDto[]> {
  const store = useStore();
  return useFlow(useCallback((v: (s: UpdateGroupDto[]) => void, e) => store.subscribeUpdates(v, e), [store]));
}

export function useTelegramLink(): FlowState<TelegramLinkDto> {
  const store = useStore();
  return useFlow(useCallback((v: (s: TelegramLinkDto) => void, e) => store.subscribeTelegramLink(v, e), [store]));
}

/** The value of a ready stream, else undefined — for chrome that simply hides while loading. */
export function valueOf<T>(state: FlowState<T>): T | undefined {
  return state.status === 'ready' ? state.value : undefined;
}
