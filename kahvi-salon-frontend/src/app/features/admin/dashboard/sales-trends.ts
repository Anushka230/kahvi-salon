import { Component, computed, effect, inject, input, signal } from '@angular/core';

import { AnOverview, Review } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { formatPrice } from '../../../core/util/format';

const W = 720, H = 300, PL = 60, PR = 16, PT = 14, PB = 56;
const R = 56, C = 2 * Math.PI * R;
const STAR = ['#16a34a', '#2f9be0', '#f2c94c', '#f2994a', '#eb5757'];   // 5..1 stars
const money = (v: number) => formatPrice(v);
const short = (v: number) => (v >= 1000 ? '$' + +(v / 1000).toFixed(1) + 'k' : '$' + Math.round(v));
const MON = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function niceMax(m: number): number {
  if (m <= 0) return 1;
  const mag = Math.pow(10, Math.floor(Math.log10(m)));
  return Math.ceil(m / mag) * mag;
}

/** Sales trend (area), year-over-year, visits, staff performance by sales and customer rating donuts. */
@Component({
  selector: 'app-sales-trends',
  template: `
    <div class="st-top">
      <div class="st-kpi">
        <span class="st-lbl">Total sales</span>
        <div class="st-row"><strong>{{ money(overview().kpis.revenue) }}</strong>
          @if (yoy(); as y) { <span class="st-yoy" [class.up]="y.pct >= 0">{{ y.pct >= 0 ? '▲' : '▼' }} {{ abs(y.pct) }}% <small>vs same period last year</small></span> }
          @else { <span class="muted"><small>no prior-year sales to compare</small></span> }
        </div>
      </div>
      <div class="st-kpi">
        <span class="st-lbl">Total visits</span>
        <div class="st-row st-split">
          <div><strong>{{ overview().kpis.uniqueCustomers }}</strong></div>
          <div><span class="st-lbl">New</span><strong>{{ overview().kpis.newCustomers }}</strong></div>
          <div><span class="st-lbl">Return</span><strong>{{ overview().kpis.returningCustomers }}</strong></div>
        </div>
      </div>
    </div>

    <div class="st-grid">
      <div class="st-card st-wide">
        <h3>Sales trend</h3>
        @if (pts().length > 1) {
          <svg [attr.viewBox]="'0 0 ' + w + ' ' + h" class="st-svg" role="img" aria-label="Sales trend">
            <defs><linearGradient id="stfill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3b82f6" stop-opacity=".25" /><stop offset="1" stop-color="#3b82f6" stop-opacity="0" /></linearGradient></defs>
            @for (t of ticks(); track t.y) {
              <line [attr.x1]="pl" [attr.x2]="w - pr" [attr.y1]="t.y" [attr.y2]="t.y" stroke="#e5e7eb" stroke-dasharray="3 4" />
              <text [attr.x]="pl - 8" [attr.y]="t.y + 4" text-anchor="end" class="st-ax">{{ t.label }}</text>
            }
            <path [attr.d]="area()" fill="url(#stfill)" />
            <path [attr.d]="line()" fill="none" stroke="#1d6fdc" stroke-width="2.5" />
            @for (p of pts(); track p.x) {
              <circle [attr.cx]="p.x" [attr.cy]="p.y" r="3" fill="#1d6fdc"><title>{{ p.label }}: {{ money(p.value) }}</title></circle>
              @if (p.show) { <text [attr.x]="p.x" [attr.y]="h - PBv + 16" text-anchor="end" class="st-ax" [attr.transform]="'rotate(-40 ' + p.x + ' ' + (h - PBv + 16) + ')'">{{ p.label }}</text> }
            }
          </svg>
          <p class="muted st-note">{{ note() }}</p>
        } @else { <p class="muted">Not enough sales in this period to draw a trend.</p> }
      </div>

      <div class="st-card">
        <h3>Average rating</h3>
        @if (ratings(); as r) {
          <svg viewBox="0 0 160 160" class="st-donut" role="img" aria-label="Average rating">
            @for (s of r.slices; track s.star) {
              <circle cx="80" cy="80" [attr.r]="rr" fill="none" [attr.stroke]="s.color" stroke-width="24" [attr.stroke-dasharray]="s.dash" [attr.stroke-dashoffset]="s.offset" transform="rotate(-90 80 80)"><title>{{ s.star }} star: {{ s.count }}</title></circle>
            }
            <text x="80" y="72" text-anchor="middle" class="st-ax">Average</text>
            <text x="80" y="96" text-anchor="middle" class="st-big">{{ r.avg }}</text>
          </svg>
          <p class="st-leg">@for (s of r.slices; track s.star) { <span><i [style.background]="s.color"></i>{{ s.star }}</span> }</p>
        } @else { <p class="muted">No published customer reviews yet.</p> }
      </div>

      <div class="st-card">
        <h3>Feedbacks</h3>
        @if (ratings(); as r) {
          <svg viewBox="0 0 160 160" class="st-donut" role="img" aria-label="Feedback">
            <circle cx="80" cy="80" [attr.r]="rr" fill="none" stroke="#eb5757" stroke-width="24" />
            <circle cx="80" cy="80" [attr.r]="rr" fill="none" stroke="#2f9be0" stroke-width="24" [attr.stroke-dasharray]="r.posDash" transform="rotate(-90 80 80)" />
            <text x="80" y="72" text-anchor="middle" class="st-ax">Total</text>
            <text x="80" y="96" text-anchor="middle" class="st-big">{{ r.total }}</text>
          </svg>
          <p class="st-leg"><span><i style="background:#2f9be0"></i>Positive (4-5★) {{ r.positive }}</span><span><i style="background:#eb5757"></i>Negative (1-3★) {{ r.total - r.positive }}</span></p>
        } @else { <p class="muted">No published customer reviews yet.</p> }
      </div>

      <div class="st-card st-wide">
        <h3>Staff performance by sales</h3>
        @if (bars().length) {
          <svg [attr.viewBox]="'0 0 ' + w + ' 280'" class="st-svg" role="img" aria-label="Staff performance by sales">
            @for (t of barTicks(); track t.y) {
              <line [attr.x1]="pl" [attr.x2]="w - pr" [attr.y1]="t.y" [attr.y2]="t.y" stroke="#e5e7eb" stroke-dasharray="3 4" />
              <text [attr.x]="pl - 8" [attr.y]="t.y + 4" text-anchor="end" class="st-ax">{{ t.label }}</text>
            }
            @for (b of bars(); track b.name) {
              <rect [attr.x]="b.x" y="14" [attr.width]="b.w" height="200" fill="#16a34a" fill-opacity=".07" rx="3" />
              <rect [attr.x]="b.x" [attr.y]="b.y" [attr.width]="b.w" [attr.height]="b.h" fill="#16a34a" rx="3"><title>{{ b.name }}: {{ money(b.value) }}</title></rect>
              <text [attr.x]="b.x + b.w / 2" y="236" text-anchor="middle" class="st-ax">{{ b.label }}</text>
            }
          </svg>
        } @else { <p class="muted">No staff sales in this period.</p> }
      </div>
    </div>
  `,
  styles: [`
    .st-top { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 1rem; margin: 1rem 0; }
    .st-kpi { background: #fff; border: 1px solid #eef0f4; border-radius: .9rem; padding: .8rem 1.1rem; box-shadow: 0 4px 16px rgba(15,23,42,.05); }
    .st-lbl { display: block; font-size: .75rem; color: #64748b; }
    .st-row { display: flex; align-items: baseline; gap: .8rem; flex-wrap: wrap; }
    .st-row strong { font-size: 1.5rem; }
    .st-split { justify-content: space-between; } .st-split > div { text-align: left; }
    .st-yoy { color: #dc2626; font-weight: 600; } .st-yoy.up { color: #16a34a; } .st-yoy small { font-weight: 400; color: #64748b; }
    .st-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: 1.25rem; margin-bottom: 1.5rem; }
    .st-card { background: #fff; border: 1px solid #eef0f4; border-radius: 1rem; padding: 1.2rem 1.4rem; box-shadow: 0 6px 24px rgba(15,23,42,.05); }
    .st-wide { grid-column: 1 / -1; }
    .st-card h3 { margin: 0 0 .75rem; font-size: 1.05rem; }
    .st-svg { width: 100%; height: auto; } .st-ax { font-size: 11px; fill: #64748b; }
    .st-big { font-size: 24px; font-weight: 700; fill: #0f172a; }
    .st-donut { display: block; width: 200px; max-width: 100%; margin: 0 auto; }
    .st-leg { display: flex; flex-wrap: wrap; gap: .4rem 1rem; justify-content: center; font-size: .85rem; margin: .5rem 0 0; }
    .st-leg i { display: inline-block; width: 10px; height: 10px; border-radius: 50%; margin-right: .3rem; }
    .st-note { font-size: .8rem; margin: 0; }
  `],
})
export class SalesTrends {
  private readonly api = inject(AdminApi);
  readonly overview = input.required<AnOverview>();

  protected readonly w = W; protected readonly h = H; protected readonly pl = PL; protected readonly pr = PR; protected readonly rr = R;
  protected readonly PBv = PB;
  protected readonly money = money;
  protected abs(n: number): number { return Math.abs(n); }

  private readonly reviews = signal<Review[]>([]);
  private readonly prior = signal<number | null>(null);

  constructor() {
    this.api.reviews().subscribe({ next: (r) => this.reviews.set(r.filter((x) => x.published)), error: () => undefined });
    // the same period one year earlier, for the year-over-year change
    effect(() => {
      const o = this.overview();
      const back = (d: string) => (Number(d.slice(0, 4)) - 1) + d.slice(4);
      this.prior.set(null);
      this.api.analytics(back(o.from), back(o.to)).subscribe({ next: (p) => this.prior.set(p.kpis.revenue), error: () => undefined });
    });
  }

  protected readonly yoy = computed(() => {
    const p = this.prior();
    if (!p) return null;
    return { pct: Math.round(((this.overview().kpis.revenue - p) / p) * 1000) / 10 };
  });

  /** Sales per month (or per day when the range is short). */
  private readonly series = computed(() => {
    const days = this.overview().byDay;
    const daily = days.length <= 45;
    const m = new Map<string, number>();
    for (const d of days) {
      const k = daily ? d.date : d.date.slice(0, 7);
      m.set(k, (m.get(k) ?? 0) + d.revenue);
    }
    return { daily, rows: [...m.entries()] };
  });

  protected note(): string { return this.series().daily ? 'Sales per day.' : 'Sales per month.'; }
  private readonly max = computed(() => niceMax(Math.max(0, ...this.series().rows.map((r) => r[1]))));

  protected readonly pts = computed(() => {
    const rows = this.series().rows, n = rows.length, daily = this.series().daily;
    const step = Math.max(1, Math.ceil(n / 14));
    return rows.map(([k, value], i) => ({
      value, show: i % step === 0,
      label: daily ? k.slice(5) : MON[Number(k.slice(5)) - 1] + ' ' + k.slice(2, 4),
      x: PL + (n === 1 ? 0 : (i / (n - 1)) * (W - PL - PR)),
      y: PT + (1 - value / this.max()) * (H - PT - PB),
    }));
  });

  protected readonly line = computed(() => {
    const p = this.pts();
    if (p.length < 2) return '';
    const lo = PT, hi = H - PB;
    let d = `M${p[0].x},${p[0].y}`;
    for (let i = 0; i < p.length - 1; i++) {
      const a = p[i - 1] ?? p[i], b = p[i], c = p[i + 1], e = p[i + 2] ?? c;
      const y1 = Math.min(hi, Math.max(lo, b.y + (c.y - a.y) / 6)), y2 = Math.min(hi, Math.max(lo, c.y - (e.y - b.y) / 6));
      d += ` C${b.x + (c.x - a.x) / 6},${y1} ${c.x - (e.x - b.x) / 6},${y2} ${c.x},${c.y}`;
    }
    return d;
  });
  protected readonly area = computed(() => {
    const p = this.pts();
    return p.length < 2 ? '' : `${this.line()} L${p[p.length - 1].x},${H - PB} L${p[0].x},${H - PB} Z`;
  });
  protected readonly ticks = computed(() => [0, 1, 2, 3, 4].map((i) => ({ y: PT + (1 - i / 4) * (H - PT - PB), label: short((this.max() * i) / 4) })));

  // ---- staff performance by sales
  private readonly barMax = computed(() => niceMax(Math.max(0, ...this.overview().staff.map((s) => s.revenue))));
  protected readonly barTicks = computed(() => [0, 1, 2, 3, 4, 5].map((i) => ({ y: 214 - (i / 5) * 200, label: short((this.barMax() * i) / 5) })));
  protected readonly bars = computed(() => {
    const staff = this.overview().staff.filter((s) => s.revenue > 0).sort((a, b) => b.revenue - a.revenue).slice(0, 10);
    const slot = (W - PL - PR) / Math.max(staff.length, 1), w = Math.min(28, slot * 0.4);
    return staff.map((s, i) => {
      const h = (s.revenue / this.barMax()) * 200;
      return { name: s.name, label: s.name.length > 14 ? s.name.slice(0, 13) + '…' : s.name, value: s.revenue, w, x: PL + slot * i + (slot - w) / 2, h, y: 214 - h };
    });
  });

  // ---- ratings (published customer reviews)
  protected readonly ratings = computed(() => {
    const rs = this.reviews();
    if (!rs.length) return null;
    const counts = [5, 4, 3, 2, 1].map((star) => ({ star, count: rs.filter((r) => Math.round(r.rating) === star).length }));
    const total = rs.length;
    let acc = 0;
    const slices = counts.filter((c) => c.count > 0).map((c) => {
      const len = (c.count / total) * C;
      const s = { star: c.star, count: c.count, color: STAR[5 - c.star], dash: `${Math.max(0, len - 1.5)} ${C}`, offset: -acc };
      acc += len;
      return s;
    });
    const positive = rs.filter((r) => r.rating >= 4).length;
    return { total, slices, positive, avg: (rs.reduce((a, r) => a + r.rating, 0) / total).toFixed(1), posDash: `${(positive / total) * C} ${C}` };
  });
}
