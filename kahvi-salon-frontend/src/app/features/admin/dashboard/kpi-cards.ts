import { Component, computed, input } from '@angular/core';

import { AnKpis, AnOverview } from '../../../core/models/api.models';
import { formatPrice } from '../../../core/util/format';

interface Card { label: string; value: string; hint: string; delta: number | null; invert?: boolean; accent?: boolean; }

/** The six headline numbers for the selected period, each compared with the equally long period before it (when that has data). */
@Component({
  selector: 'app-kpi-cards',
  template: `
    <div class="kpi-grid">
      @for (c of cards(); track c.label) {
        <div class="kpi" [class.kpi--accent]="c.accent">
          <span class="kpi__label">{{ c.label }}</span>
          <strong class="kpi__value">{{ c.value }}</strong>
          <span class="kpi__foot">
            @if (c.delta !== null) {
              <span class="kpi__delta" [class.is-good]="(c.delta >= 0) !== !!c.invert" [class.is-bad]="(c.delta >= 0) === !!c.invert && c.delta !== 0">
                {{ c.delta > 0 ? '▲' : c.delta < 0 ? '▼' : '■' }} {{ abs(c.delta) }}%
              </span>
              <span class="kpi__hint">vs previous period</span>
            } @else { <span class="kpi__hint">{{ c.hint }}</span> }
          </span>
        </div>
      }
    </div>
  `,
})
export class KpiCards {
  readonly current = input.required<AnOverview>();
  /** The preceding period of equal length; null when there is none (for example "All time"). */
  readonly previous = input<AnOverview | null>(null);

  protected abs(n: number): number { return Math.abs(n); }

  private static pending(k: AnKpis): number { return Math.max(0, k.bookings - k.completed - k.cancelled - k.noShow); }

  private static change(now: number, before: number | undefined): number | null {
    if (before === undefined || before <= 0) return null;   // no reliable base to compare against
    return Math.round(((now - before) / before) * 1000) / 10;
  }

  protected readonly cards = computed<Card[]>(() => {
    const k = this.current().kpis;
    const p = this.previous()?.kpis;
    const pp = p ? KpiCards.pending(p) : undefined;
    return [
      { label: 'Total revenue', value: formatPrice(k.revenue), hint: 'Payments recorded in the period', delta: KpiCards.change(k.revenue, p?.revenue), accent: true },
      { label: 'Total bookings', value: String(k.bookings), hint: 'All appointments in the period', delta: KpiCards.change(k.bookings, p?.bookings) },
      { label: 'Completed', value: String(k.completed), hint: 'Finished appointments', delta: KpiCards.change(k.completed, p?.completed) },
      { label: 'Pending / upcoming', value: String(KpiCards.pending(k)), hint: 'Not yet completed or cancelled', delta: KpiCards.change(KpiCards.pending(k), pp) },
      { label: 'New customers', value: String(k.newCustomers), hint: 'First booking in the period', delta: KpiCards.change(k.newCustomers, p?.newCustomers) },
      { label: 'Average sale', value: formatPrice(k.averageSale), hint: 'Revenue / payments received', delta: KpiCards.change(k.averageSale, p?.averageSale), accent: true },
    ];
  });
}
