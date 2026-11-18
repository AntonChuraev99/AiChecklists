import { describe, expect, it } from 'vitest';
import type { OnError } from './contract';
import { createFlowSource } from './useFlow';

function controllable<T>() {
  let emit: ((value: T) => void) | null = null;
  let fail: OnError | null = null;
  let unsubscribed = 0;
  const subscribe = (onValue: (value: T) => void, onError: OnError) => {
    emit = onValue;
    fail = onError;
    return () => {
      unsubscribed += 1;
    };
  };
  return {
    subscribe,
    emit: (v: T) => emit?.(v),
    fail: (kind: 'offline') => fail?.({ kind }),
    unsubscribed: () => unsubscribed,
  };
}

describe('createFlowSource', () => {
  it('starts in loading and caches the snapshot by reference between emissions', () => {
    const stream = controllable<number>();
    const source = createFlowSource(stream.subscribe);
    expect(source.getSnapshot()).toEqual({ status: 'loading' });
    let notified = 0;
    source.subscribe(() => notified++);
    stream.emit(1);
    const first = source.getSnapshot();
    expect(first).toEqual({ status: 'ready', value: 1 });
    expect(source.getSnapshot()).toBe(first);
    stream.emit(2);
    expect(source.getSnapshot()).not.toBe(first);
    expect(notified).toBe(2);
  });

  it('delivers a stream error to the UI as an error state', () => {
    const stream = controllable<number>();
    const source = createFlowSource(stream.subscribe);
    source.subscribe(() => {});
    stream.fail('offline');
    expect(source.getSnapshot()).toEqual({ status: 'error', error: { kind: 'offline' } });
  });

  it('unsubscribes the stream when React unsubscribes', () => {
    const stream = controllable<number>();
    const source = createFlowSource(stream.subscribe);
    const unsubscribe = source.subscribe(() => {});
    unsubscribe();
    expect(stream.unsubscribed()).toBe(1);
  });
});
