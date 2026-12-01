import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AnCalendarMonth, AnDailyReport, AnOverview, DashboardSummary } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { downloadCsv } from '../../../core/util/export';
import { addDaysIso, formatClock, formatPrice, isPlaceholderName, todayInSalon } from '../../../core/util/format';
import { DashboardCharts } from './dashboard-charts';
import { DashboardReports } from './dashboard-reports';
import { KpiCards } from './kpi-cards';

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
type Preset = 'today' | '7' | '30' | '90' | 'month' | 'year' | 'all' | 'custom';
const STATUSES = [
  { value: '', label: 'All statuses' }, { value: 'COMPLETED', label: 'Completed' }, { value: 'CONFIRMED', label: 'Confirmed / upcoming' },
  { value: 'PENDING', label: 'Pending' }, { value: 'CANCELLED', label: 'Cancelled' }, { value: 'NO_SHOW', label: 'No-show' },
];

/**
 * Merchant dashboard. A single global date range drives the headline numbers, charts and reports; today's operations and the
 * bookings calendar sit apart from it. Every figure comes from the backend (live bookings, recorded payments and the POS import).
 */
@Component({
  selector: 'app-admin-dashboard',
  imports: [RouterLink, FormsModule, KpiCards, DashboardCharts, DashboardReports],
  templateUrl: './admin-dashboard.html',
})
export class AdminDashboard {
  private readonly api = inject(AdminApi);

  protected readonly today = todayInSalon().iso;
  protected readonly weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  protected readonly monthNames = MONTHS;
  protected readonly statuses = STATUSES;
  protected readonly presets: { key: Preset; label: string }[] = [
    { key: 'today', label: 'Today' }, { key: '7', label: '7 days' }, { key: '30', label: '30 days' }, { key: '90', label: '90 days' },
    { key: 'month', label: 'This month' }, { key: 'year', label: 'This year' }, { key: 'all', label: 'All time' },
  ];

  protected readonly summary = signal<DashboardSummary | null>(null);
  protected readonly overview = signal<AnOverview | null>(null);
  protected readonly previous = signal<AnOverview | null>(null);
  protected readonly calendar = signal<AnCalendarMonth | null>(null);
  protected readonly daily = signal<AnDailyReport | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(true);

  // ---- global date filter
  protected readonly preset = signal<Preset>('all');   // the imported history goes back to 2015, so start with everything
  protected readonly from = signal('2015-01-01');
  protected readonly to = signal(this.today);
  protected readonly year = signal('');
  protected readonly years = signal<number[]>([]);

  // ---- calendar
  protected readonly month = signal(this.today.slice(0, 7));
  protected readonly selectedDate = signal(this.today);
  protected readonly statusFilter = signal('');
  protected readonly stylistFilter = signal('');
  protected readonly stylists = signal<string[]>([]);

  constructor() {
    this.api.posMeta().subscribe({
      next: (m) => {
        const cur = Number(this.today.slice(0, 4));
        const lo = Number((m.firstAppointmentDate ?? '').slice(0, 4)) || cur;
        const hi = Math.max(Number((m.lastAppointmentDate ?? '').slice(0, 4)) || lo, cur);
        this.years.set(Array.from({ length: hi - lo + 1 }, (_, i) => hi - i));
        this.addStylists(m.stylists.map((s) => s.name));
      },
      error: () => undefined,   // the imported history is optional
    });
    this.api.staff().subscribe({ next: (list) => this.addStylists(list.map((s) => s.fullName)), error: () => undefined });
    this.api.dashboard().subscribe({ next: (s) => this.summary.set(s), error: (e: unknown) => this.error.set(problemMessage(e)) });
    this.loadOverview();
    this.loadCalendar();
    this.loadDaily();
  }

  private addStylists(names: string[]): void {
    this.stylists.set([...new Set([...this.stylists(), ...names.filter((n) => !isPlaceholderName(n))])].sort((a, b) => a.localeCompare(b)));
  }

  // ------------------------------------------------------------------ global date range
  protected loadOverview(): void {
    this.loading.set(true);
    const from = this.from(), to = this.to();
    this.api.analytics(from, to).subscribe({
      next: (o) => { this.overview.set(o); this.loading.set(false); this.error.set(null); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
    // The period right before this one, same length, for the "vs previous period" comparison. Not meaningful for "All time".
    this.previous.set(null);
    if (this.preset() !== 'all') {
      const days = Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000) + 1;
      const pTo = addDaysIso(from, -1), pFrom = addDaysIso(pTo, -(days - 1));
      this.api.analytics(pFrom, pTo).subscribe({ next: (p) => { if (this.from() === from && this.to() === to) this.previous.set(p); }, error: () => undefined });
    }
  }

  protected setPreset(p: Preset): void {
    const t = this.today;
    const range: Record<Exclude<Preset, 'custom'>, [string, string]> = {
      today: [t, t], '7': [addDaysIso(t, -6), t], '30': [addDaysIso(t, -29), t], '90': [addDaysIso(t, -89), t],
      month: [t.slice(0, 8) + '01', t], year: [t.slice(0, 4) + '-01-01', t], all: ['2015-01-01', t],
    };
    if (p === 'custom') return;
    this.preset.set(p);
    this.year.set('');
    this.from.set(range[p][0]);
    this.to.set(range[p][1]);
    this.loadOverview();
  }

  protected pickYear(y: string): void {
    if (!y) return;
    this.year.set(y);
    this.preset.set('custom');
    this.from.set(y + '-01-01');
    this.to.set(Number(y) === Number(this.today.slice(0, 4)) ? this.today : y + '-12-31');
    this.loadOverview();
  }

  protected applyCustom(): void {
    if (!this.from() || !this.to() || this.from() > this.to()) { this.error.set('Choose a start date that is not after the end date.'); return; }
    this.preset.set('custom');
    this.year.set('');
    this.loadOverview();
  }

  protected readonly rangeLabel = computed(() => (this.preset() === 'all' ? 'All time' : this.from() + ' to ' + this.to()));

  // ------------------------------------------------------------------ calendar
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
  protected pad(n: number): string { return String(n).padStart(2, '0'); }
  protected pickMonthPart(mm: string): void { this.month.set(this.month().slice(0, 4) + '-' + mm); this.loadCalendar(); }
  protected pickYearPart(y: string): void { if (y) { this.month.set(y + '-' + this.month().slice(5)); this.loadCalendar(); } }
  protected goToday(): void { this.month.set(this.today.slice(0, 7)); this.loadCalendar(); this.pickDay(this.today); }
  protected pickDay(iso: string): void { this.selectedDate.set(iso); this.loadDaily(); }

  protected readonly calYears = computed(() => {
    const y = Number(this.month().slice(0, 4));
    const list = this.years();
    return list.includes(y) ? list : [...list, y].sort((a, b) => b - a);
  });

  protected readonly monthTitle = computed(() => { const [y, m] = this.month().split('-').map(Number); return MONTHS[m - 1] + ' ' + y; });

  /** Bookings on a calendar day that match the selected status. */
  private count(d: { total: number; pending: number; confirmed: number; completed: number; cancelled: number; noShow: number }): number {
    switch (this.statusFilter()) {
      case 'COMPLETED': return d.completed;
      case 'CONFIRMED': return d.confirmed;
      case 'PENDING': return d.pending;
      case 'CANCELLED': return d.cancelled;
      case 'NO_SHOW': return d.noShow;
      default: return d.total;
    }
  }

  /** Calendar cells: blanks before the 1st (weeks start on Monday) followed by every day of the month. */
  protected readonly cells = computed(() => {
    const c = this.calendar();
    if (!c || c.month !== this.month()) return [];
    const first = new Date(c.days[0].date + 'T12:00:00Z').getUTCDay();
    const blanks = (first + 6) % 7;
    const shown = c.days.map((d) => this.count(d));
    const max = Math.max(1, ...shown);
    return [...Array.from({ length: blanks }, () => null), ...c.days.map((d, i) => ({ ...d, shown: shown[i], day: Number(d.date.slice(8)), heat: shown[i] / max }))];
  });

  protected readonly monthTotals = computed(() => {
    const c = this.calendar();
    if (!c) return null;
    return { shown: c.days.reduce((a, d) => a + this.count(d), 0), total: c.days.reduce((a, d) => a + d.total, 0), cancelled: c.days.reduce((a, d) => a + d.cancelled, 0) };
  });

  /** Appointments of the selected day after the status and stylist filters. */
  protected readonly dayRows = computed(() => {
    const d = this.daily();
    if (!d) return [];
    const st = this.statusFilter(), sy = this.stylistFilter().toLowerCase();
    return d.rows.filter((r) => (!st || r.status === st) && (!sy || (r.staff ?? '').toLowerCase().includes(sy)));
  });

  protected exportDay(): void {
    const d = this.daily();
    if (!d) return;
    downloadCsv(`kahvi-appointments-${d.date}.csv`, ['Time', 'Reference', 'Customer', 'Phone', 'Service', 'Stylist', 'Status', 'Price', 'Paid', 'Method'],
      this.dayRows().map((r) => [r.time, r.reference, r.customerName, r.phone, r.service, r.staff, r.status, r.price ?? '', r.paid || '', r.paymentMethod ?? '']));
  }

  // ------------------------------------------------------------------ helpers
  protected money(v: number | null | undefined): string { return formatPrice(v ?? 0); }
  protected clock(t: string): string { return formatClock(t); }
  protected telHref(phone: string): string { return 'tel:' + phone.replace(/[^+\d]/g, ''); }
  protected print(): void { window.print(); }
  protected statusLabel(s: string): string { return s === 'NO_SHOW' ? 'No-show' : s.charAt(0) + s.slice(1).toLowerCase(); }
  protected scrollTo(id: string): void { document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' }); }
}
