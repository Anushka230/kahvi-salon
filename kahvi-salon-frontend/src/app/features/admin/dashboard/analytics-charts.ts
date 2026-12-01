import { Component, computed, input, signal } from '@angular/core';

import { AnOverview } from '../../../core/models/api.models';
import { formatPrice } from '../../../core/util/format';

interface Slice { label: string; value: number; color: string; pct: number; dash: string; offset: number; }
interface Point { x: number; y: number; label: string; value: number; }

const COLORS = ['#3b82f6', '#8b5cf6', '#10b981', '#f43f5e', '#f59e0b', '#06b6d4', '#94a3b8'];
const W = 760, H = 280, PL = 56, PR = 16, PT = 16, PB = 34;
const R = 54, C = 2 * Math.PI * R;

/** Analytics charts for the dashboard: revenue growth line chart plus donut charts for every breakdown table. */
@Component({
  selector: 'app-analytics-charts',
  template: `
    <div class="ac-grid">
      <div class="ac-card ac-card--wide">
        <div class="dash-row">
          <h3 class="ac-title">{{ metric() === 'revenue' ? 'Revenue growth' : 'Bookings growth' }}</h3>
          <div class="dash-nav">
            <button class="btn btn--sm" [class.btn--dark]="metric() === 'revenue'" [class.btn--outline]="metric() !== 'revenue'" type="button" (click)="metric.set('revenue')">Revenue</button>
            <button class="btn btn--sm" [class.btn--dark]="metric() === 'bookings'" [class.btn--outline]="metric() !== 'bookings'" type="button" (click)="metric.set('bookings')">Bookings</button>
          </div>
        </div>
        @if (points().length > 1) {
          <svg class="ac-line" [attr.viewBox]="'0 0 ' + w + ' ' + h" role="img" [attr.aria-label]="metric() + ' over time'">
            @for (t of ticks(); track t.y) {
              <line [attr.x1]="pl" [attr.x2]="w - pr" [attr.y1]="t.y" [attr.y2]="t.y" stroke="#e5e7eb" stroke-dasharray="3 4" />
              <text [attr.x]="pl - 8" [attr.y]="t.y + 4" text-anchor="end" class="ac-axis">{{ t.label }}</text>
            }
            <path [attr.d]="area()" fill="#f43f5e" fill-opacity=".08" />
            <path [attr.d]="path()" fill="none" stroke="#f43f5e" stroke-width="3" stroke-linecap="round" />
            @for (p of points(); track p.x) {
              <circle [attr.cx]="p.x" [attr.cy]="p.y" r="4" fill="#fff" stroke="#f43f5e" stroke-width="2"><title>{{ p.label }}: {{ fmt(p.value) }}</title></circle>
            }
            @for (l of xLabels(); track l.x) { <text [attr.x]="l.x" [attr.y]="h - 10" text-anchor="middle" class="ac-axis">{{ l.label }}</text> }
          </svg>
          <p class="muted ac-note">{{ bucketNote() }}</p>
        } @else { <p class="muted">Not enough data in this period to draw a trend.</p> }
      </div>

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
  protected readonly metric = signal<'revenue' | 'bookings'>('revenue');

  protected readonly w = W; protected readonly h = H; protected readonly pl = PL; protected readonly pr = PR; protected readonly r = R;

  protected fmt(v: number): string { return this.metric() === 'revenue' || v % 1 !== 0 || v > 1e6 ? formatPrice(v) : String(v); }

  /** Days are bucketed (day / week / month) so a multi-year range stays readable. */
  private readonly buckets = computed(() => {
    const days = this.overview().byDay;
    const mode = days.length > 400 ? 'month' : days.length > 75 ? 'week' : 'day';
    const map = new Map<string, number>();
    for (const d of days) {
      let key = d.date;
      if (mode === 'month') key = d.date.slice(0, 7);
      else if (mode === 'week') {
        const t = new Date(d.date + 'T12:00:00Z');
        t.setUTCDate(t.getUTCDate() - ((t.getUTCDay() + 6) % 7));
        key = t.toISOString().slice(0, 10);
      }
      map.set(key, (map.get(key) ?? 0) + (this.metric() === 'revenue' ? d.revenue : d.bookings));
    }
    return { mode, rows: [...map.entries()] };
  });

  protected bucketNote(): string {
    const m = this.buckets().mode;
    return m === 'day' ? 'One point per day.' : m === 'week' ? 'One point per week (starting Monday).' : 'One point per month.';
  }

  private readonly max = computed(() => {
    const m = Math.max(0, ...this.buckets().rows.map((r) => r[1]));
    if (m <= 0) return 1;
    const mag = Math.pow(10, Math.floor(Math.log10(m)));
    return Math.ceil(m / mag) * mag;
  });

  protected readonly points = computed<Point[]>(() => {
    const rows = this.buckets().rows;
    const n = rows.length;
    return rows.map(([label, value], i) => ({
      label, value,
      x: PL + (n === 1 ? 0 : (i / (n - 1)) * (W - PL - PR)),
      y: PT + (1 - value / this.max()) * (H - PT - PB),
    }));
  });

  /** Smooth curve through the points (Catmull-Rom converted to cubic Béziers). */
  protected readonly path = computed(() => {
    const p = this.points();
    if (p.length < 2) return '';
    let d = `M${p[0].x},${p[0].y}`;
    for (let i = 0; i < p.length - 1; i++) {
      const p0 = p[i - 1] ?? p[i], p1 = p[i], p2 = p[i + 1], p3 = p[i + 2] ?? p2;
      const lo = PT, hi = H - PB;
      const c1y = Math.min(hi, Math.max(lo, p1.y + (p2.y - p0.y) / 6));
      const c2y = Math.min(hi, Math.max(lo, p2.y - (p3.y - p1.y) / 6));
      d += ` C${p1.x + (p2.x - p0.x) / 6},${c1y} ${p2.x - (p3.x - p1.x) / 6},${c2y} ${p2.x},${p2.y}`;
    }
    return d;
  });

  protected readonly area = computed(() => {
    const p = this.points();
    return p.length < 2 ? '' : `${this.path()} L${p[p.length - 1].x},${H - PB} L${p[0].x},${H - PB} Z`;
  });

  protected readonly ticks = computed(() =>
    [0, 1, 2, 3, 4].map((i) => ({ y: PT + (1 - i / 4) * (H - PT - PB), label: this.fmt((this.max() * i) / 4) })));

  protected readonly xLabels = computed(() => {
    const p = this.points();
    const step = Math.max(1, Math.ceil(p.length / 8));
    return p.filter((_, i) => i % step === 0).map((q) => ({ x: q.x, label: q.label.length > 7 ? q.label.slice(5) : q.label }));
  });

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
