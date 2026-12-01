import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AnCalendarMonth, AnDailyReport, AnHour, AnOverview, DashboardSummary } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { addDaysIso, formatClock, formatPrice, todayInSalon } from '../../../core/util/format';
import { PosSheet } from '../pos/pos-sheet';
import { AnalyticsCharts } from './analytics-charts';
import { SalesTrends } from './sales-trends';

type Metric = 'revenue' | 'bookings';
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

/**
 * Merchant dashboard: monthly booking calendar, daily report, sales by hour / weekday / day, and service, customer and
 * specialist breakdowns. Every figure is computed by the backend from real bookings and recorded payments.
 */
@Component({
  selector: 'app-admin-dashboard',
  imports: [RouterLink, FormsModule, PosSheet, AnalyticsCharts, SalesTrends],
  templateUrl: './admin-dashboard.html',
})
export class AdminDashboard {
  private readonly api = inject(AdminApi);

  protected readonly today = todayInSalon().iso;
  protected readonly weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

  protected readonly summary = signal<DashboardSummary | null>(null);
  protected readonly overview = signal<AnOverview | null>(null);
  protected readonly calendar = signal<AnCalendarMonth | null>(null);
  protected readonly daily = signal<AnDailyReport | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(true);

  protected from = addDaysIso(this.today, -29);
  protected to = this.today;
  protected readonly month = signal(this.today.slice(0, 7));
  protected readonly selectedDate = signal(this.today);
  protected readonly hourMetric = signal<Metric>('revenue');

  /** Years that have bookings (from the first imported appointment to the current year), newest first. */
  protected readonly years = signal<number[]>([]);
  protected readonly salesYear = signal('');

  constructor() {
    this.api.posMeta().subscribe({
      next: (m) => {
        const lo = Number((m.firstAppointmentDate ?? '').slice(0, 4)) || Number(this.today.slice(0, 4));
        const hi = Math.max(Number((m.lastAppointmentDate ?? '').slice(0, 4)) || lo, Number(this.today.slice(0, 4)));
        const out: number[] = [];
        for (let y = hi; y >= lo; y--) out.push(y);
        this.years.set(out);
      },
      error: () => undefined,   // the year pickers simply stay empty if the history is unavailable
    });
    this.api.dashboard().subscribe({ next: (s) => this.summary.set(s), error: (e: unknown) => this.error.set(problemMessage(e)) });
    this.loadOverview();
    this.loadCalendar();
    this.loadDaily();
  }

  // ------------------------------------------------------------------ loading
  protected loadOverview(): void {
    this.loading.set(true);
    this.api.analytics(this.from, this.to).subscribe({
      next: (o) => { this.overview.set(o); this.loading.set(false); this.error.set(null); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected preset(days: number): void {
    this.to = this.today;
    this.from = addDaysIso(this.today, -(days - 1));
    this.loadOverview();
  }

  /** Everything: from the first imported record (sheets go back to 2015) up to today. */
  protected allTime(): void {
    this.salesYear.set('');
    this.from = '2015-01-01';
    this.to = this.today;
    this.loadOverview();
  }

  protected loadCalendar(): void {
    this.api.calendar(this.month()).subscribe({ next: (c) => this.calendar.set(c), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected loadDaily(): void {
    this.api.dailyReport(this.selectedDate()).subscribe({ next: (d) => this.daily.set(d), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected shiftMonth(delta: number): void {
    const [y, m] = this.month().split('-').map(Number);
    const d = new Date(Date.UTC(y, m - 1 + delta, 1));
    this.month.set(d.getUTCFullYear() + '-' + String(d.getUTCMonth() + 1).padStart(2, '0'));
    this.loadCalendar();
  }

  /** Jump the bookings calendar to the same month of another year. */
  protected pickYear(year: string): void {
    if (!year) return;
    this.month.set(year + '-' + this.month().slice(5));
    this.loadCalendar();
  }

  protected readonly monthNames = MONTHS;
  protected pad(n: number): string { return String(n).padStart(2, '0'); }

  /** Years offered by the calendar: always includes the one being shown. */
  protected readonly calYears = computed(() => {
    const y = Number(this.month().slice(0, 4));
    const list = this.years();
    return list.includes(y) ? list : [...list, y].sort((a, b) => b - a);
  });

  protected pickMonth(mm: string): void {
    this.month.set(this.month().slice(0, 4) + '-' + mm);
    this.loadCalendar();
  }

  protected goToday(): void {
    this.month.set(this.today.slice(0, 7));
    this.loadCalendar();
    this.pickDay(this.today);
  }

  /** Show sales & performance for one whole calendar year. */
  protected pickSalesYear(year: string): void {
    this.salesYear.set(year);
    if (!year) return;
    this.from = year + '-01-01';
    this.to = year + '-12-31';
    this.loadOverview();
  }

  protected pickDay(iso: string): void { this.selectedDate.set(iso); this.loadDaily(); }

  // ------------------------------------------------------------------ view helpers
  protected readonly monthTitle = computed(() => {
    const [y, m] = this.month().split('-').map(Number);
    return MONTHS[m - 1] + ' ' + y;
  });

  /** Calendar cells: blanks before the 1st (weeks start on Monday) followed by every day of the month. */
  protected readonly cells = computed(() => {
    const c = this.calendar();
    if (!c || c.month !== this.month()) return [];
    const first = new Date(c.days[0].date + 'T12:00:00Z').getUTCDay();   // 0 = Sunday
    const blanks = (first + 6) % 7;
    const max = Math.max(1, ...c.days.map((d) => d.total));
    return [
      ...Array.from({ length: blanks }, () => null),
      ...c.days.map((d) => ({ ...d, day: Number(d.date.slice(8)), heat: d.total / max })),
    ];
  });

  protected readonly monthTotals = computed(() => {
    const c = this.calendar();
    return c ? { total: c.days.reduce((a, d) => a + d.total, 0), cancelled: c.days.reduce((a, d) => a + d.cancelled, 0) } : null;
  });

  /** Business-hour range of the hourly chart: the hours with activity, padded by one hour either side (min 9-18). */
  protected readonly hours = computed<AnHour[]>(() => {
    const o = this.overview();
    if (!o) return [];
    const active = o.byHour.filter((h) => h.bookings > 0 || h.revenue > 0).map((h) => h.hour);
    const lo = Math.max(0, Math.min(9, ...(active.length ? active : [9])) - (active.length ? 1 : 0));
    const hi = Math.min(23, Math.max(18, ...(active.length ? active : [18])) + (active.length ? 1 : 0));
    return o.byHour.filter((h) => h.hour >= lo && h.hour <= hi);
  });

  protected value(x: { revenue: number; bookings: number }): number { return this.hourMetric() === 'revenue' ? x.revenue : x.bookings; }
  protected pct(v: number, all: number[]): number { const m = Math.max(0, ...all); return m > 0 ? Math.max(2, Math.round((v / m) * 100)) : 0; }
  protected staffRevenues(): number[] { return (this.overview()?.staff ?? []).map((s) => s.revenue); }
  protected hourValues(): number[] { return this.hours().map((h) => this.value(h)); }
  protected weekdayValues(): number[] { return (this.overview()?.byWeekday ?? []).map((w) => this.value(w)); }
  protected dayValues(): number[] { return (this.overview()?.byDay ?? []).map((d) => this.value(d)); }

  protected hourLabel(h: number): string { return formatClock(String(h).padStart(2, '0') + ':00'); }
  protected shown(v: number): string { return this.hourMetric() === 'revenue' ? this.money(v) : String(v); }
  protected money(v: number | null | undefined): string { return formatPrice(v ?? 0); }
  protected hasSales(): boolean { const o = this.overview(); return !!o && (o.kpis.revenue > 0 || o.kpis.bookings > 0); }
  protected clock(t: string): string { return formatClock(t); }
  protected telHref(phone: string): string { return 'tel:' + phone.replace(/[^+\d]/g, ''); }
  protected shortDate(iso: string): string { return iso.slice(5).replace('-', '/'); }
  protected print(): void { window.print(); }

  protected payTime(iso: string): string {
    return new Date(iso).toLocaleString('en-US', { timeZone: 'America/Chicago', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
  }
  protected clockOf(iso: string): string {
    return new Date(iso).toLocaleTimeString('en-US', { timeZone: 'America/Chicago', hour: 'numeric', minute: '2-digit' });
  }

  /** Round-number top of the day-by-day chart, so the axis reads naturally. */
  protected axisMax(): number {
    const m = Math.max(0, ...this.dayValues());
    if (m <= 0) return 0;
    const mag = Math.pow(10, Math.floor(Math.log10(m)));
    return Math.ceil(m / mag) * mag;
  }
  protected barPct(v: number): number { const m = this.axisMax(); return m > 0 ? Math.max(v > 0 ? 2 : 0, Math.round((v / m) * 100)) : 0; }
  protected tickLabel(v: number): string { return this.hourMetric() === 'revenue' ? this.money(v) : String(v); }
  protected hasDaySales(): boolean { return this.dayValues().some((v) => v > 0); }
  protected paymentsTotal(): number { return (this.overview()?.payments ?? []).reduce((a, p) => a + p.amount, 0); }
}
