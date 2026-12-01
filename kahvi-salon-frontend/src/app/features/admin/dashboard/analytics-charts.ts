import { Component, computed, input } from '@angular/core';

import { AnOverview } from '../../../core/models/api.models';
import { formatPrice } from '../../../core/util/format';

interface Slice { label: string; value: number; color: string; pct: number; dash: string; offset: number; }

const COLORS = ['#3b82f6', '#8b5cf6', '#10b981', '#f43f5e', '#f59e0b', '#06b6d4', '#94a3b8'];
const R = 54, C = 2 * Math.PI * R;

/** Analytics charts for the dashboard: donut charts for every breakdown table. */
@Component({
  selector: 'app-analytics-charts',
  template: `
    <div class="ac-grid">
      @for (d of donuts(); track d.title) {
        <div class="ac-card">
          <h3 class="ac-title">{{ d.title }}</h3>
          @if (d.slices.length) {
            <svg class="ac-donut" viewBox="0 0 160 160" role="img" [attr.aria-label]="d.title">
              <circle cx="80" cy="80" [attr.r]="r" fill="none" stroke="#f1f5f9" stroke-width="22" />
              @for (s of d.slices; track s.label) {
                <circle cx="80" cy="80" [attr.r]="r" fill="none" [attr.stroke]="s.color" stroke-width="22"
                        [attr.stroke-dasharray]="s.dash" [attr.stroke-dashoffset]="s.offset" transform="rotate(-90 80 80)"><title>{{ s.label }}: {{ d.money ? fmt(s.value) : s.value }} ({{ s.pct }}%)</title></circle>
              }
              <text x="80" y="76" text-anchor="middle" class="ac-total">{{ d.money ? fmt(d.total) : d.total }}</text>
              <text x="80" y="94" text-anchor="middle" class="ac-axis">total</text>
            </svg>
            <ul class="ac-legend">
              @for (s of d.slices; track s.label) {
                <li><i [style.background]="s.color"></i><span>{{ s.label }}</span><b>{{ d.money ? fmt(s.value) : s.value }}</b><em>{{ s.pct }}%</em></li>
              }
            </ul>
          } @else { <p class="muted">No data in this period.</p> }
        </div>
      }
    </div>
  `,
  styles: [`
    .ac-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(300px, 1fr)); gap: 1.25rem; margin: 1rem 0 1.5rem; }
    .ac-card { background: #fff; border: 1px solid #eef0f4; border-radius: 1.25rem; padding: 1.25rem 1.4rem; box-shadow: 0 6px 24px rgba(15,23,42,.05); }
    .ac-card--wide { grid-column: 1 / -1; }
    .ac-title { margin: 0 0 .75rem; font-size: .8rem; letter-spacing: .12em; text-transform: uppercase; }
    .ac-line { width: 100%; height: auto; }
    .ac-axis { font-size: 11px; fill: #64748b; }
    .ac-total { font-size: 15px; font-weight: 700; fill: #0f172a; }
    .ac-note { font-size: .8rem; margin: .25rem 0 0; }
    .ac-donut { display: block; width: 190px; max-width: 100%; margin: 0 auto .75rem; }
    .ac-legend { list-style: none; margin: 0; padding: 0; font-size: .85rem; }
    .ac-legend li { display: grid; grid-template-columns: 12px 1fr auto 44px; gap: .5rem; align-items: center; padding: .2rem 0; }
    .ac-legend i { width: 12px; height: 12px; border-radius: 3px; display: inline-block; }
    .ac-legend em { font-style: normal; color: #64748b; text-align: right; }
  `],
})
export class AnalyticsCharts {
  readonly overview = input.required<AnOverview>();

  protected readonly r = R;

  protected fmt(v: number): string { return formatPrice(v); }

  private slices(items: { label: string; value: number }[], top = 6): { slices: Slice[]; total: number } {
    const sorted = items.filter((i) => i.value > 0).sort((a, b) => b.value - a.value);
    const shown = sorted.slice(0, top);
    const rest = sorted.slice(top).reduce((a, i) => a + i.value, 0);
    if (rest > 0) shown.push({ label: 'Other', value: rest });
    const total = shown.reduce((a, i) => a + i.value, 0);
    let acc = 0;
    return {
      total,
      slices: shown.map((i, n) => {
        const len = (i.value / total) * C;
        const s: Slice = { label: i.label, value: i.value, color: COLORS[n % COLORS.length], pct: Math.round((i.value / total) * 100),
          dash: `${Math.max(0, len - 2)} ${C}`, offset: -acc };
        acc += len;
        return s;
      }),
    };
  }

  protected readonly donuts = computed(() => {
    const o = this.overview();
    const k = o.kpis;
    const other = Math.max(0, k.bookings - k.completed - k.cancelled - k.noShow);
    const mk = (title: string, items: { label: string; value: number }[], money: boolean) => ({ title, money, ...this.slices(items) });
    return [
      mk('Booking status', [{ label: 'Completed', value: k.completed }, { label: 'Cancelled', value: k.cancelled }, { label: 'No-show', value: k.noShow }, { label: 'Upcoming / pending', value: other }], false),
      mk('Payment methods', o.paymentMethods.map((m) => ({ label: m.method, value: m.amount })), true),
      mk('Services by revenue', o.services.map((s) => ({ label: s.name, value: s.revenue })), true),
      mk('Services by bookings', o.services.map((s) => ({ label: s.name, value: s.bookings })), false),
      mk('Specialists by revenue', o.staff.map((s) => ({ label: s.name, value: s.revenue })), true),
      mk('Specialists by bookings', o.staff.map((s) => ({ label: s.name, value: s.bookings })), false),
      mk('Customers', [{ label: 'New', value: k.newCustomers }, { label: 'Returning', value: k.returningCustomers }], false),
      mk('Top customers by spend', o.topCustomers.map((c) => ({ label: c.name, value: c.spent })), true),
      mk('Bookings by weekday', o.byWeekday.map((d) => ({ label: d.name, value: d.bookings })), false),
    ];
  });
}
