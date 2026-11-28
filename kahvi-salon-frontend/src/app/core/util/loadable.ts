import { Signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Observable, catchError, map, of, startWith } from 'rxjs';

import { problemMessage } from './errors';

export type Loadable<T> = { status: 'loading' } | { status: 'error'; message: string } | { status: 'ready'; data: T };

/** Turns a request into a signal with explicit loading / error / ready states. Call from an injection context. */
export function loadable<T>(source: Observable<T>): Signal<Loadable<T>> {
  return toSignal(
    source.pipe(
      map((data): Loadable<T> => ({ status: 'ready', data })),
      catchError((e: unknown) => of<Loadable<T>>({ status: 'error', message: problemMessage(e) })),
      startWith<Loadable<T>>({ status: 'loading' }),
    ),
    { requireSync: true },
  );
}
