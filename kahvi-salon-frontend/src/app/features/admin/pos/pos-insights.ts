import { Component, computed, inject, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Observable, catchError, forkJoin, map, of, startWith, switchMap } from 'rxjs';

import { PosFilter, PosHourStat, PosPeriodStat, PosStylistStat, PosSummary } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { formatClock } from '../../../core/util/format';
import { loadable } from '../../../core/util/loadable';
import { PosRecords } from './pos-records';

type Scope = 'all' | 'month' | 'day';
interface Insights { summary: PosSummary; stylists: PosStylistStat[]; hours: PosHourStat[]; trend: PosPeriodStat[]; }
type InsightsState = { status: 'loading' } | { status: 'error'; message: string } | { status: 'ready'; data: Insights };

/** Dashboard section driven by the imported POS history: date/month/stylist filters, totals, tables and record lists. */
@Component({
  selector: 'app-pos-insights',
  imports: [PosRecords],
  templateUrl: './pos-insights.html',
})
export class PosInsights {
  private readonly api = inject(AdminApi);

  protected readonly meta = loadable(this.api.posMeta());
  protected readonly scope = signal<Scope>('all');
  protected readonly month = signal('');
  protected readonly day = signal('');
  protected readonly stylistId = signal<number | undefined>(undefined);

  /** The filter sent to the API. An incomplete choice (month scope but no month picked yet) means "all dates". */
  protected readonly filter = computed<PosFilter>(() => {
    const f: PosFilter = {};
    if (this.scope() === 'month' && this.month()) f.month = this.month();
    if (this.scope() === 'day' && this.day()) f.date = this.day();
    const s = this.stylistId();
    if (s !== undefined) f.stylistId = s;
    return f;
  });

  protected readonly state = toSignal(
    toObservable(this.filter).pipe(
      switchMap((f): Observable<InsightsState> =>
        forkJoin({
          summary: this.api.posSummary(f),
          stylists: this.api.posByStylist(f),
          hours: this.api.posByHour(f),
          // Daily rows for a chosen month, monthly rows otherwise; a single day has nothing to trend.
          trend: f.date ? of([] as PosPeriodStat[]) : this.api.posReport(f, f.month ? 'DAY' : 'MONTH'),
        }).pipe(
          map((data): InsightsState => ({ status: 'ready', data })),
          catchError((e: unknown) => of<InsightsState>({ status: 'error', message: problemMessage(e) })),
          startWith<InsightsState>({ status: 'loading' }),
        )),
    ),
    { initialValue: { status: 'loading' } as InsightsState },
  );

  /** Typed view of the ready data for the template (null while loading / on error). */
  protected readonly data = computed<Insights | null>(() => { const s = this.state(); return s.status === 'ready' ? s.data : null; });
  protected readonly error = computed<string | null>(() => { const s = this.state(); return s.status === 'error' ? s.message : null; });
  protected readonly loading = computed(() => this.state().status === 'loading');
  protected readonly stylistMax = computed(() => this.max((this.data()?.stylists ?? []).map((x) => x.appointments)));
  protected readonly hourMax = computed(() => this.max((this.data()?.hours ?? []).map((x) => x.appointments)));
  protected readonly trendMax = computed(() => this.max((this.data()?.trend ?? []).map((x) => x.appointments)));

  protected setScope(v: string): void { this.scope.set(v as Scope); }
  protected setStylist(v: string): void { this.stylistId.set(v ? Number(v) : undefined); }
  protected setMonth(v: string): void { this.month.set(v); }
  protected setDay(v: string): void { this.day.set(v); }

  protected hourLabel(h: number): string { return formatClock(h + ':00'); }
  protected pct(value: number, max: number): number { return max > 0 ? Math.max(2, Math.round((value / max) * 100)) : 0; }
  protected max(values: number[]): number { return values.length ? Math.max(...values) : 0; }
  protected num(n: number): string { return n.toLocaleString('en-US'); }
  protected periodLabel(p: string): string {
    if (p.length === 7) return new Date(p + '-01T12:00:00').toLocaleDateString('en-US', { month: 'short', year: 'numeric' });
    return new Date(p + 'T12:00:00').toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric' });
  }
  protected scopeText(): string {
    const f = this.filter();
    if (f.date) return new Date(f.date + 'T12:00:00').toLocaleDateString('en-US', { dateStyle: 'full' });
    if (f.month) return new Date(f.month + '-01T12:00:00').toLocaleDateString('en-US', { month: 'long', year: 'numeric' });
    return 'All dates';
  }
}
