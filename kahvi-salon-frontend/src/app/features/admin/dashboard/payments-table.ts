import { Component, computed, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AnPayment } from '../../../core/models/api.models';
import { downloadCsv } from '../../../core/util/export';
import { SALON_TZ, formatPrice } from '../../../core/util/format';

type SortKey = 'recordedAt' | 'customerName' | 'service' | 'staff' | 'method' | 'amount' | 'reference';

/** Payment record: search, filters, sorting, pagination, CSV export and a details row. Imported POS invoices carry a badge. */
@Component({
  selector: 'app-payments-table',
  imports: [FormsModule],
  template: `
    <div class="tbl-bar">
      <input type="search" class="tbl-search" placeholder="Search customer, invoice or phone" [ngModel]="q()" (ngModelChange)="q.set($event); page.set(0)" aria-label="Search payments">
      <select aria-label="Stylist" [ngModel]="staff()" (ngModelChange)="staff.set($event); page.set(0)"><option value="">All stylists</option>@for (s of staffList(); track s) { <option [value]="s">{{ s }}</option> }</select>
      <select aria-label="Service" [ngModel]="service()" (ngModelChange)="service.set($event); page.set(0)"><option value="">All services</option>@for (s of serviceList(); track s) { <option [value]="s">{{ s }}</option> }</select>
      <select aria-label="Method" [ngModel]="method()" (ngModelChange)="method.set($event); page.set(0)"><option value="">All methods</option>@for (s of methodList(); track s) { <option [value]="s">{{ s }}</option> }</select>
      <input type="date" [ngModel]="from()" (ngModelChange)="from.set($event); page.set(0)" aria-label="From date"><span class="muted">to</span>
      <input type="date" [ngModel]="to()" (ngModelChange)="to.set($event); page.set(0)" aria-label="To date">
      <button class="btn btn--outline btn--sm" type="button" (click)="reset()">Clear</button>
      <button class="btn btn--dark btn--sm" type="button" (click)="export()" [disabled]="!rows().length">Export CSV</button>
    </div>
    <p class="muted tbl-sum">{{ rows().length }} of {{ payments().length }} payments · <strong>{{ money(total()) }}</strong> @if (posCount()) { · {{ posCount() }} imported by POS }</p>
    <div class="table-wrap"><table class="data">
      <thead><tr>
        @for (c of cols; track c.key) { <th><button type="button" class="th-btn" (click)="sortBy(c.key)">{{ c.label }}@if (sort() === c.key) { <span aria-hidden="true">{{ dir() === 1 ? ' ▲' : ' ▼' }}</span> }</button></th> }
        <th></th>
      </tr></thead>
      <tbody>
        @for (p of visible(); track p.reference + p.recordedAt) {
          <tr>
            <td>{{ stamp(p.recordedAt) }}</td>
            <td>{{ p.customerName }}</td>
            <td>{{ p.service }}</td>
            <td>{{ p.staff || '-' }}</td>
            <td>{{ p.method }}</td>
            <td class="num">{{ money(p.amount) }}</td>
            <td>{{ p.reference }} @if (isPos(p)) { <span class="badge badge--pos" title="Historical record imported from the POS Excel sheets">Imported by POS</span> }</td>
            <td><button type="button" class="link-btn" (click)="toggle(p)">{{ open() === key(p) ? 'Hide' : 'Details' }}</button></td>
          </tr>
          @if (open() === key(p)) {
            <tr class="detail-row"><td colspan="8">
              <dl class="detail">
                <div><dt>Customer</dt><dd>{{ p.customerName }}</dd></div>
                <div><dt>Phone</dt><dd>{{ p.phone || '-' }}</dd></div>
                <div><dt>Invoice / reference</dt><dd>{{ p.reference }}</dd></div>
                <div><dt>Service(s)</dt><dd>{{ p.service }}</dd></div>
                <div><dt>Stylist</dt><dd>{{ p.staff || '-' }}</dd></div>
                <div><dt>Payment method</dt><dd>{{ p.method }}</dd></div>
                <div><dt>Amount</dt><dd>{{ money(p.amount) }}</dd></div>
                <div><dt>Recorded</dt><dd>{{ stamp(p.recordedAt) }} (Central time)</dd></div>
                <div><dt>Source</dt><dd>{{ isPos(p) ? 'Historical POS import (Excel)' : 'Recorded in this system' }}</dd></div>
              </dl>
            </td></tr>
          }
        } @empty { <tr><td colspan="8" class="center muted">No payments match.</td></tr> }
      </tbody>
    </table></div>
    <div class="pager">
      <span>Page {{ page() + 1 }} of {{ pages() }}</span>
      <span class="dash-nav">
        <select aria-label="Rows per page" [ngModel]="size()" (ngModelChange)="size.set(+$event); page.set(0)"><option [ngValue]="10">10</option><option [ngValue]="25">25</option><option [ngValue]="50">50</option></select>
        <button class="btn btn--outline btn--sm" type="button" [disabled]="page() === 0" (click)="page.set(page() - 1)">Previous</button>
        <button class="btn btn--outline btn--sm" type="button" [disabled]="page() + 1 >= pages()" (click)="page.set(page() + 1)">Next</button>
      </span>
    </div>
  `,
})
export class PaymentsTable {
  readonly payments = input.required<AnPayment[]>();

  protected readonly cols: { key: SortKey; label: string }[] = [
    { key: 'recordedAt', label: 'Recorded' }, { key: 'customerName', label: 'Customer' }, { key: 'service', label: 'Service' },
    { key: 'staff', label: 'Stylist' }, { key: 'method', label: 'Method' }, { key: 'amount', label: 'Amount' }, { key: 'reference', label: 'Invoice' },
  ];

  protected readonly q = signal('');
  protected readonly staff = signal('');
  protected readonly service = signal('');
  protected readonly method = signal('');
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly sort = signal<SortKey>('recordedAt');
  protected readonly dir = signal<1 | -1>(-1);
  protected readonly page = signal(0);
  protected readonly size = signal(10);
  protected readonly open = signal<string | null>(null);

  protected readonly money = (v: number) => formatPrice(v);
  protected isPos(p: AnPayment): boolean { return p.reference.startsWith('POS-'); }
  protected key(p: AnPayment): string { return p.reference + '|' + p.recordedAt; }
  protected toggle(p: AnPayment): void { this.open.set(this.open() === this.key(p) ? null : this.key(p)); }
  protected stamp(iso: string): string { return new Date(iso).toLocaleString('en-US', { timeZone: SALON_TZ, month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit' }); }
  private day(iso: string): string { return new Date(iso).toLocaleDateString('en-CA', { timeZone: SALON_TZ }); }

  private uniq(f: (p: AnPayment) => string | null | undefined): string[] { return [...new Set(this.payments().map(f).filter((x): x is string => !!x))].sort(); }
  protected readonly staffList = computed(() => this.uniq((p) => p.staff));
  protected readonly methodList = computed(() => this.uniq((p) => p.method));
  /** Invoices can list several services separated by commas; offer each one individually. */
  protected readonly serviceList = computed(() => [...new Set(this.payments().flatMap((p) => p.service.split(',').map((s) => s.trim())).filter(Boolean))].sort());

  protected readonly rows = computed(() => {
    const q = this.q().trim().toLowerCase(), f = this.from(), t = this.to();
    const k = this.sort(), d = this.dir();
    const out = this.payments().filter((p) =>
      (!q || p.customerName.toLowerCase().includes(q) || p.reference.toLowerCase().includes(q) || (p.phone ?? '').replace(/\D/g, '').includes(q.replace(/\D/g, '') || '\u0001') || (p.phone ?? '').toLowerCase().includes(q)) &&
      (!this.staff() || p.staff === this.staff()) && (!this.method() || p.method === this.method()) &&
      (!this.service() || p.service.split(',').map((s) => s.trim()).includes(this.service())) &&
      (!f || this.day(p.recordedAt) >= f) && (!t || this.day(p.recordedAt) <= t));
    return out.sort((a, b) => {
      const x = a[k] ?? '', y = b[k] ?? '';
      return (typeof x === 'number' && typeof y === 'number' ? x - y : String(x).localeCompare(String(y))) * d;
    });
  });

  protected readonly total = computed(() => this.rows().reduce((a, p) => a + p.amount, 0));
  protected readonly posCount = computed(() => this.rows().filter((p) => this.isPos(p)).length);
  protected readonly pages = computed(() => Math.max(1, Math.ceil(this.rows().length / this.size())));
  protected readonly visible = computed(() => this.rows().slice(this.page() * this.size(), (this.page() + 1) * this.size()));

  protected sortBy(k: SortKey): void {
    if (this.sort() === k) this.dir.set(this.dir() === 1 ? -1 : 1); else { this.sort.set(k); this.dir.set(k === 'amount' || k === 'recordedAt' ? -1 : 1); }
    this.page.set(0);
  }

  protected reset(): void { this.q.set(''); this.staff.set(''); this.service.set(''); this.method.set(''); this.from.set(''); this.to.set(''); this.page.set(0); }

  protected export(): void {
    downloadCsv('kahvi-payments.csv', ['Recorded (Central)', 'Customer', 'Phone', 'Service', 'Stylist', 'Method', 'Amount', 'Invoice / reference', 'Source'],
      this.rows().map((p) => [this.stamp(p.recordedAt), p.customerName, p.phone, p.service, p.staff, p.method, p.amount.toFixed(2), p.reference, this.isPos(p) ? 'POS import' : 'This system']));
  }
}
