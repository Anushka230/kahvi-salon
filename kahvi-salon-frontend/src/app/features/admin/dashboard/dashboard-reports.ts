import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AnOverview, PosServiceLineRow } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { downloadCsv } from '../../../core/util/export';
import { formatPrice, isPlaceholderName } from '../../../core/util/format';
import { PayRow, PaymentsTable } from './payments-table';

type Tab = 'payments' | 'services' | 'staff' | 'customers' | 'methods';

/**
 * Detailed reports for the selected period. The Excel (POS) sheet rows are part of these tables, not a separate section:
 * payments carry the sheet's columns, and stylists and services from the sheets appear alongside the live ones.
 */
@Component({
  selector: 'app-dashboard-reports',
  imports: [RouterLink, PaymentsTable],
  template: `
    <section class="panel" id="reports">
      <div class="dash-row"><h2>Reports</h2><span class="muted">{{ overview().from }} to {{ overview().to }}</span></div>
      <div class="admin-tabs" role="tablist">
        @for (t of tabs; track t.key) { <button type="button" role="tab" [class.is-active]="tab() === t.key" [attr.aria-selected]="tab() === t.key" (click)="tab.set(t.key)">{{ t.label }}</button> }
      </div>
      @if (sheetError()) { <p class="alert alert--error" role="alert">{{ sheetError() }}</p> }

      @switch (tab()) {
        @case ('payments') {
          <p class="muted rep-note">Includes the rows from the Excel sheets (start/end time, phone, status, walk-in, pay type, tip, invoice, booked on). Sheet rows with no payment date are listed but not counted in revenue.</p>
          <app-payments-table [payments]="payRows()" />
        }

        @case ('services') {
          <div class="rep-head"><span class="muted">Services from bookings and from the Excel sheets. Services with no recorded sales are marked.</span><button class="btn btn--dark btn--sm" type="button" (click)="exportServices()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Service</th><th>Category</th><th class="num">Bookings</th><th class="num">Sheet lines</th><th class="num">Revenue</th></tr></thead>
            <tbody>@for (s of serviceRows(); track s.name) { <tr><td>{{ s.name }}</td><td>{{ s.category }}</td><td class="num">{{ s.bookings }}</td><td class="num">{{ s.sheet }}</td><td class="num">@if (s.revenue > 0) { {{ money(s.revenue) }} } @else { <span class="badge badge--zero">No sales recorded</span> }</td></tr> } @empty { <tr><td colspan="5" class="center muted">No bookings in this period.</td></tr> }</tbody>
          </table></div>
        }

        @case ('staff') {
          <div class="rep-head"><span class="muted">Stylists from bookings and from the Excel sheets. "Sheet lines" counts the service lines in the sheets credited to the stylist.</span><button class="btn btn--dark btn--sm" type="button" (click)="exportStaff()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Stylist</th><th class="num">Bookings</th><th class="num">Completed</th><th class="num">Cancelled</th><th class="num">Sheet lines</th><th class="num">Revenue</th></tr></thead>
            <tbody>@for (s of staffRows(); track s.name) { <tr><td>{{ s.name }}</td><td class="num">{{ s.bookings }}</td><td class="num">{{ s.completed }}</td><td class="num">{{ s.cancelled }}</td><td class="num">{{ s.sheet }}</td><td class="num">@if (s.revenue > 0) { {{ money(s.revenue) }} } @else { <span class="badge badge--zero">No sales recorded</span> }</td></tr> } @empty { <tr><td colspan="6" class="center muted">No stylist activity in this period.</td></tr> }</tbody>
          </table></div>
        }

        @case ('customers') {
          <div class="rep-head"><span class="muted">{{ overview().kpis.uniqueCustomers }} customers booked: {{ overview().kpis.newCustomers }} new, {{ overview().kpis.returningCustomers }} returning. Top customers by spend:</span>
            <span class="dash-nav"><a class="btn btn--outline btn--sm" routerLink="/admin/customers">All customers</a><button class="btn btn--dark btn--sm" type="button" (click)="exportCustomers()">Export CSV</button></span></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Customer</th><th>Contact</th><th class="num">Bookings</th><th class="num">Spent</th></tr></thead>
            <tbody>@for (c of overview().topCustomers; track c.phone + c.name) { <tr><td>{{ c.name }}</td><td>{{ c.phone }}<br><small class="muted">{{ c.email }}</small></td><td class="num">{{ c.bookings }}</td><td class="num">{{ money(c.spent) }}</td></tr> } @empty { <tr><td colspan="4" class="center muted">No customers in this period.</td></tr> }</tbody>
          </table></div>
        }

        @case ('methods') {
          <div class="rep-head"><span class="muted">How customers paid in this period (including the pay types in the Excel sheets).</span><button class="btn btn--dark btn--sm" type="button" (click)="exportMethods()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Method</th><th class="num">Payments</th><th class="num">Amount</th></tr></thead>
            <tbody>@for (m of overview().paymentMethods; track m.method) { <tr><td>{{ m.method }}</td><td class="num">{{ m.payments }}</td><td class="num">{{ money(m.amount) }}</td></tr> } @empty { <tr><td colspan="3" class="center muted">No payments recorded in this period.</td></tr> }</tbody>
          </table></div>
        }
      }
    </section>
  `,
  styles: [`.rep-head { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: .6rem; margin-bottom: .8rem; } .rep-note { font-size: .85rem; margin: 0 0 .7rem; }`],
})
export class DashboardReports {
  private readonly api = inject(AdminApi);
  readonly overview = input.required<AnOverview>();
  protected readonly tab = signal<Tab>('payments');
  protected readonly tabs: { key: Tab; label: string }[] = [
    { key: 'payments', label: 'Payments' }, { key: 'services', label: 'Services' }, { key: 'staff', label: 'Stylists' },
    { key: 'customers', label: 'Customers' }, { key: 'methods', label: 'Payment methods' },
  ];
  protected readonly range = computed(() => `${this.overview().from}_to_${this.overview().to}`);
  protected money(v: number): string { return formatPrice(v); }

  // ---- the Excel (POS) sheet lines for the selected range, loaded 100 at a time
  protected readonly lines = signal<PosServiceLineRow[]>([]);
  protected readonly sheetError = signal<string | null>(null);

  constructor() {
    effect((onCleanup) => {
      const { from, to } = this.overview();
      let cancelled = false;
      onCleanup(() => { cancelled = true; });
      const acc: PosServiceLineRow[] = [];
      const next = (page: number): void => {
        this.api.posServiceLines({ from, to }, page, 100).subscribe({
          next: (r) => {
            if (cancelled) return;
            acc.push(...r.content);
            if (page + 1 < r.totalPages && page < 50) next(page + 1); else { this.lines.set(acc); this.sheetError.set(null); }
          },
          error: () => { if (!cancelled) this.sheetError.set('The Excel sheet rows could not be loaded; the tables show live data only.'); },
        });
      };
      next(0);
    });
  }

  /** Payments from the overview, enriched with the sheet columns, plus sheet rows that are not counted as revenue. */
  protected readonly payRows = computed<PayRow[]>(() => {
    const byInvoice = new Map<string, PosServiceLineRow[]>();
    for (const l of this.lines()) if (l.invoiceId) (byInvoice.get(l.invoiceId) ?? byInvoice.set(l.invoiceId, []).get(l.invoiceId)!).push(l);
    const blank = { startTime: null, endTime: null, walkin: null, status: null, tip: null, bookedOn: null, counted: true };
    const seen = new Set<string>();
    const rows: PayRow[] = this.overview().payments.map((p) => {
      const inv = p.reference.startsWith('POS-') ? p.reference.slice(4) : null;
      const ls = inv ? byInvoice.get(inv) : undefined;
      if (!inv || !ls?.length) return { ...p, ...blank };
      seen.add(inv);
      const times = (f: 'startTime' | 'endTime') => ls.map((l) => l[f]).filter((t): t is string => !!t).sort();
      return {
        ...p, phone: ls.find((l) => l.phone)?.phone ?? p.phone,
        startTime: times('startTime')[0] ?? null, endTime: times('endTime').slice(-1)[0] ?? null,
        walkin: ls.every((l) => l.walkin), status: ls[0].status, tip: Math.max(0, ...ls.map((l) => l.tipAmount ?? 0)) || null,
        bookedOn: ls.map((l) => l.createdAt).filter((t): t is string => !!t).sort()[0] ?? null,
        method: ls[0].payType ?? p.method, counted: true,
      };
    });
    // Sheet rows that did not become a counted payment: unpaid lines, and invoices with an amount but no payment date.
    const groups = new Map<string, PosServiceLineRow[]>();
    for (const l of this.lines()) {
      if (l.invoiceId && seen.has(l.invoiceId)) continue;
      if (l.payAmount && l.paidAt && /^(?!.*(break|lunch|closed|holiday)).*$/i.test(l.customerName ?? '') && !/^\s*\*/.test(l.customerName ?? '')) continue;   // counted elsewhere
      const key = l.invoiceId ?? 'L' + l.id;
      (groups.get(key) ?? groups.set(key, []).get(key)!).push(l);
    }
    for (const [key, ls] of groups) {
      const f = ls[0];
      if (/(break|lunch|closed|holiday)/i.test(f.customerName ?? '') || /^\s*\*/.test(f.customerName ?? '')) continue;   // staff placeholders, not customers
      rows.push({
        recordedAt: f.paidAt ?? '', reference: 'POS-' + key, customerName: f.customerName || 'Walk-in', phone: f.phone ?? '',
        service: [...new Set(ls.map((l) => l.serviceName))].join(', '),
        staff: [...new Set(ls.map((l) => l.stylistName).filter((n): n is string => !!n))].join(', '),
        method: f.payType ?? '-', amount: Math.max(0, ...ls.map((l) => l.payAmount ?? 0)),
        startTime: ls.map((l) => l.startTime).filter((t): t is string => !!t).sort()[0] ?? null,
        endTime: ls.map((l) => l.endTime).filter((t): t is string => !!t).sort().slice(-1)[0] ?? null,
        walkin: ls.every((l) => l.walkin), status: f.status, tip: Math.max(0, ...ls.map((l) => l.tipAmount ?? 0)) || null,
        bookedOn: ls.map((l) => l.createdAt).filter((t): t is string => !!t).sort()[0] ?? null, counted: false,
      });
    }
    return rows;
  });

  /** Stylists from bookings plus any stylist that only appears in the Excel sheets. */
  protected readonly staffRows = computed(() => {
    const sheet = new Map<string, number>();
    for (const l of this.lines()) if (!isPlaceholderName(l.stylistName)) sheet.set(l.stylistName!, (sheet.get(l.stylistName!) ?? 0) + 1);
    const rows = this.overview().staff.filter((s) => !isPlaceholderName(s.name)).map((s) => ({ ...s, sheet: sheet.get(s.name) ?? 0 }));
    for (const [name, n] of sheet) if (!rows.some((r) => r.name.toLowerCase() === name.toLowerCase())) rows.push({ name, bookings: 0, completed: 0, cancelled: 0, revenue: 0, sheet: n });
    return rows.sort((a, b) => b.revenue - a.revenue || b.bookings - a.bookings || a.name.localeCompare(b.name));
  });

  protected readonly serviceRows = computed(() => {
    const sheet = new Map<string, number>();
    for (const l of this.lines()) sheet.set(l.serviceName, (sheet.get(l.serviceName) ?? 0) + 1);
    const rows = this.overview().services.map((s) => ({ ...s, sheet: sheet.get(s.name) ?? 0 }));
    for (const [name, n] of sheet) if (!rows.some((r) => r.name.toLowerCase() === name.toLowerCase())) rows.push({ name, category: 'Excel sheet', bookings: 0, revenue: 0, sheet: n });
    return rows.sort((a, b) => b.bookings - a.bookings || b.sheet - a.sheet);
  });

  protected exportServices(): void { downloadCsv(`kahvi-services-${this.range()}.csv`, ['Service', 'Category', 'Bookings', 'Sheet lines', 'Revenue'], this.serviceRows().map((s) => [s.name, s.category, s.bookings, s.sheet, s.revenue.toFixed(2)])); }
  protected exportStaff(): void { downloadCsv(`kahvi-stylists-${this.range()}.csv`, ['Stylist', 'Bookings', 'Completed', 'Cancelled', 'Sheet lines', 'Revenue'], this.staffRows().map((s) => [s.name, s.bookings, s.completed, s.cancelled, s.sheet, s.revenue.toFixed(2)])); }
  protected exportCustomers(): void { downloadCsv(`kahvi-top-customers-${this.range()}.csv`, ['Customer', 'Phone', 'Email', 'Bookings', 'Spent'], this.overview().topCustomers.map((c) => [c.name, c.phone, c.email, c.bookings, c.spent.toFixed(2)])); }
  protected exportMethods(): void { downloadCsv(`kahvi-payment-methods-${this.range()}.csv`, ['Method', 'Payments', 'Amount'], this.overview().paymentMethods.map((m) => [m.method, m.payments, m.amount.toFixed(2)])); }
}
