import { Component, effect, inject, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';

import { CustomerDetail, CustomerSummary, Page } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { NotificationsStore } from '../../../core/services/notifications-store.service';
import { problemMessage } from '../../../core/util/errors';
import { formatPrice, formatSalonDate, formatSalonDateTime } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';
import { PosHistory } from '../pos/pos-history';

@Component({
  selector: 'app-admin-customers',
  imports: [ReactiveFormsModule, Alert, PosHistory],
  templateUrl: './admin-customers.html',
})
export class AdminCustomers {
  private readonly api = inject(AdminApi);
  private readonly fb = inject(FormBuilder);
  private readonly alerts = inject(NotificationsStore);

  protected readonly page = signal<Page<CustomerSummary> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly detail = signal<CustomerDetail | null>(null);
  protected readonly saving = signal(false);
  protected notes = '';

  protected readonly filter = this.fb.nonNullable.group({ q: '' });

  constructor() {
    this.load(0);
    effect(() => { if (this.alerts.version() > 0) untracked(() => { if (!this.detail()) this.load(this.page()?.page ?? 0); }); });
  }

  protected load(p: number): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.customers(this.filter.controls.q.value.trim(), p).subscribe({
      next: (r) => { this.page.set(r); this.loading.set(false); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected search(): void { this.load(0); }

  protected open(c: CustomerSummary): void {
    this.api.customer(c.id).subscribe({
      next: (d) => { this.detail.set(d); this.notes = d.notes ?? ''; },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected close(): void { this.detail.set(null); }

  protected saveNotes(): void {
    const d = this.detail();
    if (!d) return;
    this.saving.set(true);
    this.api.saveCustomerNotes(d.customer.id, this.notes).subscribe({
      next: (res) => { this.saving.set(false); this.detail.set(res); this.notice.set('Notes saved.'); },
      error: (e: unknown) => { this.saving.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected exportCsv(): void {
    this.api.exportCustomers().subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'kahvi-customers.csv';
        a.click();
        URL.revokeObjectURL(url);
      },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected shortId(id: string): string { return 'C-' + id.replace(/-/g, '').slice(0, 8).toUpperCase(); }
  protected completed(d: CustomerDetail): number { return d.appointments.filter((a) => a.status === 'COMPLETED').length; }
  /** Money actually collected from this customer's appointments (refunded/unpaid amounts are not counted). */
  protected spent(d: CustomerDetail): number { return d.customer.totalSpent ?? d.appointments.reduce((a, x) => a + (x.amountPaid ?? 0), 0); }

  protected date(iso: string | null): string { return iso ? formatSalonDate(iso, { month: 'short', day: 'numeric', year: 'numeric', timeZone: 'America/Chicago' }) : '—'; }
  protected when(iso: string): string { return formatSalonDateTime(iso); }
  protected money(v: number | null): string { return v === null || v === undefined ? '—' : formatPrice(v); }
}
