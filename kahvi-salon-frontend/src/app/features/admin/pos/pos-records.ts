import { Component, DestroyRef, computed, effect, inject, input, signal, untracked } from '@angular/core';

import {
  Page, PosAppointmentRow, PosCallRow, PosCallSummary, PosCustomerDetail, PosCustomerRow, PosFilter, PosServiceLineRow,
} from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { formatClock, formatPrice } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';

export type PosTab = 'appointments' | 'customers' | 'calls' | 'lines';
type Tab = PosTab;
const ALL_TABS: PosTab[] = ['appointments', 'customers', 'calls', 'lines'];

/** Searchable, paged record lists for the imported POS history. Phone numbers are masked except in the customer detail. */
@Component({
  selector: 'app-pos-records',
  imports: [Alert],
  templateUrl: './pos-records.html',
})
export class PosRecords {
  private readonly api = inject(AdminApi);
  private readonly destroyRef = inject(DestroyRef);

  readonly filter = input.required<PosFilter>();

  /** Which record types to offer; the first one is shown initially. With a single tab the tab bar and heading are hidden. */
  readonly tabs = input<PosTab[]>(ALL_TABS);
  readonly heading = input<string | null>('Records');
  private readonly picked = signal<Tab | null>(null);
  protected readonly tab = computed<Tab>(() => this.picked() ?? this.tabs()[0]);
  protected readonly q = signal('');
  protected readonly pageNo = signal(0);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly appointments = signal<Page<PosAppointmentRow> | null>(null);
  protected readonly customers = signal<Page<PosCustomerRow> | null>(null);
  protected readonly calls = signal<Page<PosCallRow> | null>(null);
  protected readonly callSummary = signal<PosCallSummary | null>(null);
  protected readonly lines = signal<Page<PosServiceLineRow> | null>(null);
  protected readonly detail = signal<PosCustomerDetail | null>(null);

  private seq = 0;
  private lastFilterKey = '';

  constructor() {
    effect(() => {
      const f = this.filter();
      const tab = this.tab();
      const q = this.q();
      const page = this.pageNo();
      untracked(() => this.load(f, tab, q, page));
    });
    // A new date/stylist selection starts again from page 1.
    effect(() => {
      const key = JSON.stringify(this.filter());
      untracked(() => { if (key !== this.lastFilterKey) { this.lastFilterKey = key; this.pageNo.set(0); } });
    });
    this.destroyRef.onDestroy(() => { this.seq = -1; });
  }

  private load(f: PosFilter, tab: Tab, q: string, page: number): void {
    const mine = ++this.seq;
    this.loading.set(true);
    this.error.set(null);
    const done = (): boolean => mine === this.seq;           // ignore answers that arrived after a newer request
    const fail = (e: unknown): void => { if (done()) { this.loading.set(false); this.error.set(problemMessage(e)); } };
    switch (tab) {
      case 'appointments':
        this.api.posAppointments(f, q, page).subscribe({ next: (r) => { if (done()) { this.appointments.set(r); this.loading.set(false); } }, error: fail });
        break;
      case 'customers':
        this.api.posCustomers(f, q, page).subscribe({ next: (r) => { if (done()) { this.customers.set(r); this.loading.set(false); } }, error: fail });
        break;
      case 'calls':
        this.api.posCalls(f, q, page).subscribe({ next: (r) => { if (done()) { this.calls.set(r); this.loading.set(false); } }, error: fail });
        this.api.posCallSummary(f).subscribe({ next: (r) => { if (done()) this.callSummary.set(r); }, error: () => undefined });
        break;
      case 'lines':
        this.api.posServiceLines(f, page).subscribe({ next: (r) => { if (done()) { this.lines.set(r); this.loading.set(false); } }, error: fail });
        break;
    }
  }

  protected selectTab(t: Tab): void { this.q.set(''); this.pageNo.set(0); this.picked.set(t); }
  protected search(v: string): void { this.pageNo.set(0); this.q.set(v.trim()); }
  protected go(p: number): void { this.pageNo.set(p); }

  protected open(id: number): void {
    this.api.posCustomer(id).subscribe({
      next: (d) => this.detail.set(d),
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }
  protected close(): void { this.detail.set(null); }

  protected clock(t: string | null): string { return t ? formatClock(t) : '—'; }
  protected money(v: number | null): string { return v === null || v === undefined ? '—' : formatPrice(v); }
  protected num(n: number): string { return n.toLocaleString('en-US'); }
  protected day(iso: string | null): string {
    return iso ? new Date(iso.slice(0, 10) + 'T12:00:00').toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }) : '—';
  }
  /** Timestamps from the POS are local salon wall-clock times with no zone, so they are shown as-is. */
  protected stamp(iso: string | null): string {
    if (!iso) return '—';
    return this.day(iso) + ' ' + formatClock(iso.slice(11, 16));
  }
  protected statusLabel(s: string): string {
    return ({ Close: 'Completed', Open: 'Open', Progress: 'In progress', Cancel: 'Cancelled' } as Record<string, string>)[s] ?? s;
  }
  protected statusClass(s: string): string {
    return ({ Close: 'COMPLETED', Open: 'CONFIRMED', Progress: 'PENDING', Cancel: 'CANCELLED' } as Record<string, string>)[s] ?? 'PENDING';
  }
}
