import { Component, computed, input, signal } from '@angular/core';

import { AnOverview } from '../../../core/models/api.models';
import { PALETTE } from '../../../core/util/export';
import { formatClock, formatPrice, isPlaceholderName } from '../../../core/util/format';
import { TrendChart } from './trend-chart';

const R = 56, C = 2 * Math.PI * R;

/** The six charts the main dashboard keeps: revenue trend, booking trend, booking status, sales by hour, staff performance, top services. */
@Component({
  selector: 'app-dashboard-charts',
  imports: [TrendChart],
  template: `
    <div class="dc-grid">
      <section class="dc-card dc-span2">
        <h3>Revenue trend</h3>
        <app-trend-chart [days]="revenueDays()" [money]="true" color="#a58446" label="Revenue trend" />
      </section>

      <section class="dc-card">
        <h3>Booking status</h3>
        @if (status().total) {
          <svg viewBox="0 0 160 160" class="dc-donut" role="img" aria-label="Booking status">
            <circle cx="80" cy="80" [attr.r]="r" fill="none" stroke="#f4ede2" stroke-width="22" />
            @for (s of status().slices; track s.label) {
              <circle cx="80" cy="80" [attr.r]="r" fill="none" [attr.stroke]="s.color" stroke-width="22" [attr.stroke-dasharray]="s.dash" [attr.stroke-dashoffset]="s.offset" transform="rotate(-90 80 80)"><title>{{ s.label }}: {{ s.value }}</title></circle>
            }
            <text x="80" y="78" text-anchor="middle" class="dc-big">{{ status().total }}</text>
            <text x="80" y="95" text-anchor="middle" class="dc-ax">bookings</text>
          </svg>
          <ul class="dc-legend">@for (s of status().slices; track s.label) { <li><i [style.background]="s.color"></i><span>{{ s.label }}</span><b>{{ s.value }}</b><em>{{ s.pct }}%</em></li> }</ul>
        } @else { <p class="muted">No bookings in this period.</p> }
      </section>

      <section class="dc-card dc-span2">
        <h3>Booking trend</h3>
        <app-trend-chart [days]="bookingDays()" color="#3a281d" label="Booking trend" />
      </section>

      <section class="dc-card">
        <div class="dash-row"><h3>Sales by hour</h3>
          <div class="seg">
            <button type="button" [class.is-on]="hourMetric() === 'revenue'" (click)="hourMetric.set('revenue')">Sales $</button>
            <button type="button" [class.is-on]="hourMetric() === 'bookings'" (click)="hourMetric.set('bookings')">Bookings</button>
          </div>
        </div>
        @if (hours().length) {
          <div class="bars">
            @for (h of hours(); track h.hour) {
              <div class="bars__row" [class.is-peak]="h.hour === overview().peakHour">
                <span class="bars__label">{{ hourLabel(h.hour) }}</span>
                <span class="bars__track"><span class="bars__fill" [style.width.%]="pct(h.v, hourMax())"></span></span>
                <span class="bars__val">{{ shown(h.v) }}</span>
              </div>
            }
          </div>
        } @else { <p class="muted">No activity in this period.</p> }
      </section>

      <section class="dc-card dc-span2">
        <h3>Staff performance</h3>
        @if (staff().length) {
          <div class="bars">
            @for (s of staff(); track s.name) {
              <div class="bars__row bars__row--wide">
                <span class="bars__label" [title]="s.name">{{ s.name }}</span>
                <span class="bars__track"><span class="bars__fill bars__fill--dark" [style.width.%]="pct(s.revenue, staffMax())"></span></span>
                <span class="bars__val">{{ money(s.revenue) }} <small class="muted">· {{ s.bookings }} bookings</small></span>
              </div>
            }
          </div>
        } @else { <p class="muted">No staff activity in this period.</p> }
      </section>

      <section class="dc-card dc-span3">
        <h3>Top services</h3>
        @if (services().length) {
          <div class="bars">
            @for (s of services(); track s.name) {
              <div class="bars__row bars__row--wide">
                <span class="bars__label" [title]="s.name">{{ s.name }}</span>
                <span class="bars__track"><span class="bars__fill" [style.width.%]="pct(s.bookings, serviceMax())"></span></span>
                <span class="bars__val">{{ s.bookings }} bookings <small class="muted">· {{ s.revenue > 0 ? money(s.revenue) : 'no sales recorded' }}</small></span>
              </div>
            }
          </div>
        } @else { <p class="muted">No bookings in this period.</p> }
      </section>
    </div>
  `,
  styles: [`
    .dc-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1.25rem; margin-bottom: 1.5rem; }
    .dc-card { background: #fff; border: 1px solid var(--line); border-radius: 8px; padding: 1.2rem 1.3rem; box-shadow: 0 2px 10px rgba(58,40,29,.04); min-width: 0; }
    .dc-card h3 { margin: 0 0 .7rem; font-size: 1.25rem; }
    .dc-span2 { grid-column: span 2; } .dc-span3 { grid-column: 1 / -1; }
    @media (max-width: 1100px) { .dc-grid { grid-template-columns: 1fr; } .dc-span2, .dc-span3 { grid-column: auto; } }
    .dc-donut { display: block; width: 180px; max-width: 100%; margin: 0 auto .6rem; }
    .dc-big { font-size: 26px; font-weight: 600; fill: #3a281d; font-family: var(--serif); } .dc-ax { font-size: 11px; fill: #6b5444; }
    .dc-legend { list-style: none; margin: 0; padding: 0; font-size: .85rem; }
    .dc-legend li { display: grid; grid-template-columns: 12px 1fr auto 42px; gap: .5rem; align-items: center; padding: .18rem 0; }
    .dc-legend i { width: 12px; height: 12px; border-radius: 3px; } .dc-legend em { font-style: normal; color: #6b5444; text-align: right; }
    .seg { display: inline-flex; border: 1px solid var(--line); border-radius: 6px; overflow: hidden; }
    .seg button { background: #fff; border: 0; padding: .3rem .7rem; font: inherit; font-size: .8rem; cursor: pointer; color: #6b5444; }
    .seg button.is-on { background: #3a281d; color: #fff; }
    .bars__row--wide { grid-template-columns: minmax(90px, 160px) 1fr auto; }
    .bars__label { overflow: hidden; text-overflow: ellipsis; }
    .bars__fill--dark { background: #3a281d; }
  `],
})
export class DashboardCharts {
  readonly overview = input.required<AnOverview>();
  protected readonly r = R;
  protected readonly hourMetric = signal<'revenue' | 'bookings'>('revenue');

  protected readonly revenueDays = computed(() => this.overview().byDay.map((d) => ({ date: d.date, value: d.revenue })));
  protected readonly bookingDays = computed(() => this.overview().byDay.map((d) => ({ date: d.date, value: d.bookings })));

  protected readonly status = computed(() => {
    const k = this.overview().kpis;
    const open = Math.max(0, k.bookings - k.completed - k.cancelled - k.noShow);
    const items = [
      { label: 'Completed', value: k.completed, color: PALETTE[2] },
      { label: 'Upcoming / pending', value: open, color: PALETTE[1] },
      { label: 'Cancelled', value: k.cancelled, color: PALETTE[5] },
      { label: 'No-show', value: k.noShow, color: PALETTE[4] },
    ].filter((i) => i.value > 0);
    const total = items.reduce((a, i) => a + i.value, 0);
    let acc = 0;
    return {
      total,
      slices: items.map((i) => {
        const len = (i.value / total) * C;
        const s = { ...i, pct: Math.round((i.value / total) * 100), dash: `${Math.max(0, len - 1.5)} ${C}`, offset: -acc };
        acc += len;
        return s;
      }),
    };
  });

  /** Business-hour range with activity, padded by an hour either side. */
  protected readonly hours = computed(() => {
    const rows = this.overview().byHour.map((h) => ({ hour: h.hour, v: this.hourMetric() === 'revenue' ? h.revenue : h.bookings, any: h.bookings > 0 || h.revenue > 0 }));
    const act = rows.filter((r) => r.any).map((r) => r.hour);
    if (!act.length) return [];
    const lo = Math.max(0, Math.min(...act) - 1), hi = Math.min(23, Math.max(...act) + 1);
    return rows.filter((r) => r.hour >= lo && r.hour <= hi);
  });
  protected readonly hourMax = computed(() => Math.max(0, ...this.hours().map((h) => h.v)));
  protected readonly staff = computed(() => [...this.overview().staff].filter((s) => !isPlaceholderName(s.name) && (s.bookings > 0 || s.revenue > 0)).sort((a, b) => b.revenue - a.revenue || b.bookings - a.bookings).slice(0, 10));
  protected readonly staffMax = computed(() => Math.max(0, ...this.staff().map((s) => s.revenue)));
  protected readonly services = computed(() => [...this.overview().services].sort((a, b) => b.bookings - a.bookings).slice(0, 8));
  protected readonly serviceMax = computed(() => Math.max(0, ...this.services().map((s) => s.bookings)));

  protected pct(v: number, max: number): number { return max > 0 ? Math.max(2, Math.round((v / max) * 100)) : 0; }
  protected money(v: number): string { return formatPrice(v); }
  protected shown(v: number): string { return this.hourMetric() === 'revenue' ? formatPrice(v) : String(v); }
  protected hourLabel(h: number): string { return formatClock(String(h).padStart(2, '0') + ':00'); }
}
