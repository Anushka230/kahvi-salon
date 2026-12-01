import { Component, computed, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AnOverview } from '../../../core/models/api.models';
import { downloadCsv } from '../../../core/util/export';
import { formatPrice } from '../../../core/util/format';
import { PosSheet } from '../pos/pos-sheet';
import { PaymentsTable } from './payments-table';

type Tab = 'payments' | 'services' | 'staff' | 'customers' | 'methods' | 'sheet';

/** Detailed reports for the selected period, kept out of the main dashboard. Every tab can be exported to CSV. */
@Component({
  selector: 'app-dashboard-reports',
  imports: [RouterLink, PaymentsTable, PosSheet],
  template: `
    <section class="panel" id="reports">
      <div class="dash-row"><h2>Reports</h2><span class="muted">{{ overview().from }} to {{ overview().to }}</span></div>
      <div class="admin-tabs" role="tablist">
        @for (t of tabs; track t.key) { <button type="button" role="tab" [class.is-active]="tab() === t.key" [attr.aria-selected]="tab() === t.key" (click)="tab.set(t.key)">{{ t.label }}</button> }
      </div>

      @switch (tab()) {
        @case ('payments') { <app-payments-table [payments]="overview().payments" /> }

        @case ('services') {
          <div class="rep-head"><span class="muted">{{ overview().services.length }} services booked. Services with no recorded sales are marked.</span><button class="btn btn--dark btn--sm" type="button" (click)="exportServices()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Service</th><th>Category</th><th class="num">Bookings</th><th class="num">Revenue</th></tr></thead>
            <tbody>@for (s of overview().services; track s.name) { <tr><td>{{ s.name }}</td><td>{{ s.category }}</td><td class="num">{{ s.bookings }}</td><td class="num">@if (s.revenue > 0) { {{ money(s.revenue) }} } @else { <span class="badge badge--zero">No sales recorded</span> }</td></tr> } @empty { <tr><td colspan="4" class="center muted">No bookings in this period.</td></tr> }</tbody>
          </table></div>
        }

        @case ('staff') {
          <div class="rep-head"><span class="muted">Actual bookings and revenue from recorded data. Stylists with bookings but no recorded sales are marked.</span><button class="btn btn--dark btn--sm" type="button" (click)="exportStaff()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Stylist</th><th class="num">Bookings</th><th class="num">Completed</th><th class="num">Cancelled</th><th class="num">Revenue</th></tr></thead>
            <tbody>@for (s of overview().staff; track s.name) { <tr><td>{{ s.name }}</td><td class="num">{{ s.bookings }}</td><td class="num">{{ s.completed }}</td><td class="num">{{ s.cancelled }}</td><td class="num">@if (s.revenue > 0) { {{ money(s.revenue) }} } @else { <span class="badge badge--zero">No sales recorded</span> }</td></tr> } @empty { <tr><td colspan="5" class="center muted">No stylist activity in this period.</td></tr> }</tbody>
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
          <div class="rep-head"><span class="muted">How customers paid in this period.</span><button class="btn btn--dark btn--sm" type="button" (click)="exportMethods()">Export CSV</button></div>
          <div class="table-wrap"><table class="data">
            <thead><tr><th>Method</th><th class="num">Payments</th><th class="num">Amount</th></tr></thead>
            <tbody>@for (m of overview().paymentMethods; track m.method) { <tr><td>{{ m.method }}</td><td class="num">{{ m.payments }}</td><td class="num">{{ money(m.amount) }}</td></tr> } @empty { <tr><td colspan="3" class="center muted">No payments recorded in this period.</td></tr> }</tbody>
          </table></div>
        }

        @case ('sheet') { <app-pos-sheet [from]="overview().from" [to]="overview().to" /> }
      }
    </section>
  `,
  styles: [`.rep-head { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: .6rem; margin-bottom: .8rem; }`],
})
export class DashboardReports {
  readonly overview = input.required<AnOverview>();
  protected readonly tab = signal<Tab>('payments');
  protected readonly tabs: { key: Tab; label: string }[] = [
    { key: 'payments', label: 'Payments' }, { key: 'services', label: 'Services' }, { key: 'staff', label: 'Stylists' },
    { key: 'customers', label: 'Customers' }, { key: 'methods', label: 'Payment methods' }, { key: 'sheet', label: 'Stylist sheet (POS)' },
  ];
  protected readonly range = computed(() => `${this.overview().from}_to_${this.overview().to}`);
  protected money(v: number): string { return formatPrice(v); }

  protected exportServices(): void { downloadCsv(`kahvi-services-${this.range()}.csv`, ['Service', 'Category', 'Bookings', 'Revenue'], this.overview().services.map((s) => [s.name, s.category, s.bookings, s.revenue.toFixed(2)])); }
  protected exportStaff(): void { downloadCsv(`kahvi-stylists-${this.range()}.csv`, ['Stylist', 'Bookings', 'Completed', 'Cancelled', 'Revenue'], this.overview().staff.map((s) => [s.name, s.bookings, s.completed, s.cancelled, s.revenue.toFixed(2)])); }
  protected exportCustomers(): void { downloadCsv(`kahvi-top-customers-${this.range()}.csv`, ['Customer', 'Phone', 'Email', 'Bookings', 'Spent'], this.overview().topCustomers.map((c) => [c.name, c.phone, c.email, c.bookings, c.spent.toFixed(2)])); }
  protected exportMethods(): void { downloadCsv(`kahvi-payment-methods-${this.range()}.csv`, ['Method', 'Payments', 'Amount'], this.overview().paymentMethods.map((m) => [m.method, m.payments, m.amount.toFixed(2)])); }
}
