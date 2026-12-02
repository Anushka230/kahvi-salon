import { Component, computed, input } from '@angular/core';

import { formatPrice } from '../../../core/util/format';

const W = 640, H = 250, PL = 56, PR = 14, PT = 12, PB = 52;
const MON = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function niceMax(m: number): number {
  if (m <= 0) return 1;
  const mag = Math.pow(10, Math.floor(Math.log10(m)));
  return Math.ceil(m / mag) * mag;
}

/** Smooth area chart. Days are summed into days (short ranges), weeks or months so any range stays readable. */
@Component({
  selector: 'app-trend-chart',
  template: `
    @if (pts().length > 1) {
      <svg [attr.viewBox]="'0 0 ' + w + ' ' + h" class="tc" role="img" [attr.aria-label]="label()">
        <defs><linearGradient [attr.id]="gid" x1="0" y1="0" x2="0" y2="1"><stop offset="0" [attr.stop-color]="color()" stop-opacity=".28" /><stop offset="1" [attr.stop-color]="color()" stop-opacity="0" /></linearGradient></defs>
        @for (t of ticks(); track t.y) {
          <line [attr.x1]="pl" [attr.x2]="w - pr" [attr.y1]="t.y" [attr.y2]="t.y" stroke="#e6d8c3" stroke-dasharray="3 4" />
          <text [attr.x]="pl - 8" [attr.y]="t.y + 4" text-anchor="end" class="tc__ax">{{ t.label }}</text>
        }
        <path [attr.d]="area()" [attr.fill]="'url(#' + gid + ')'" />
        <path [attr.d]="line()" fill="none" [attr.stroke]="color()" stroke-width="2.5" stroke-linejoin="round" />
        @for (p of pts(); track p.x) {
          <circle [attr.cx]="p.x" [attr.cy]="p.y" r="3.2" fill="#fff" [attr.stroke]="color()" stroke-width="2"><title>{{ p.label }}: {{ fmt(p.value) }}</title></circle>
          @if (p.show) { <text [attr.x]="p.x" [attr.y]="h - pb + 16" text-anchor="end" class="tc__ax" [attr.transform]="'rotate(-40 ' + p.x + ' ' + (h - pb + 16) + ')'">{{ p.label }}</text> }
        }
      </svg>
      <p class="tc__note">{{ note() }}</p>
    } @else { <p class="muted">Not enough data in this period to draw a trend.</p> }
  `,
  styles: [`
    .tc { width: 100%; height: auto; display: block; }
    .tc__ax { font-size: 11px; fill: #6b5444; }
    .tc__note { margin: .2rem 0 0; font-size: .78rem; color: #6b5444; }
  `],
})
export class TrendChart {
  private static n = 0;
  protected readonly gid = 'tcfill' + TrendChart.n++;
  /** One entry per day: ISO date and the value for that day. */
  readonly days = input.required<{ date: string; value: number }[]>();
  readonly money = input(false);
  readonly color = input('#a58446');
  readonly label = input('Trend');

  protected readonly w = W; protected readonly h = H; protected readonly pl = PL; protected readonly pr = PR; protected readonly pb = PB;
  protected fmt(v: number): string { return this.money() ? formatPrice(v) : String(Math.round(v)); }

  private readonly series = computed(() => {
    const days = this.days();
    const mode = days.length <= 45 ? 'day' : days.length <= 200 ? 'week' : 'month';
    const m = new Map<string, number>();
    for (const d of days) {
      let k = d.date;
      if (mode === 'month') k = d.date.slice(0, 7);
      else if (mode === 'week') { const t = new Date(d.date + 'T12:00:00Z'); t.setUTCDate(t.getUTCDate() - ((t.getUTCDay() + 6) % 7)); k = t.toISOString().slice(0, 10); }
      m.set(k, (m.get(k) ?? 0) + d.value);
    }
    return { mode, rows: [...m.entries()] };
  });

  protected note(): string { const m = this.series().mode; return m === 'day' ? 'One point per day.' : m === 'week' ? 'One point per week (starting Monday).' : 'One point per month.'; }
  private readonly max = computed(() => niceMax(Math.max(0, ...this.series().rows.map((r) => r[1]))));

  protected readonly pts = computed(() => {
    const { mode, rows } = this.series();
    const n = rows.length, step = Math.max(1, Math.ceil(n / 12));
    return rows.map(([k, value], i) => ({
      value, show: i % step === 0,
      label: mode === 'month' ? MON[Number(k.slice(5)) - 1] + ' ' + k.slice(2, 4) : MON[Number(k.slice(5, 7)) - 1] + ' ' + Number(k.slice(8)),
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
  protected readonly area = computed(() => { const p = this.pts(); return p.length < 2 ? '' : `${this.line()} L${p[p.length - 1].x},${H - PB} L${p[0].x},${H - PB} Z`; });
  protected readonly ticks = computed(() => [0, 1, 2, 3, 4].map((i) => {
    const v = (this.max() * i) / 4;
    return { y: PT + (1 - i / 4) * (H - PT - PB), label: this.money() ? (v >= 1000 ? '$' + +(v / 1000).toFixed(1) + 'k' : '$' + Math.round(v)) : String(Math.round(v)) };
  }));
}
