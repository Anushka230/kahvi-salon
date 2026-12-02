import { Component, OnInit, effect, inject, input, signal, untracked } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';

import { AdminAppointment, AppointmentStatus, Page, ServiceItem, Slot, StaffMember } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { NotificationsStore } from '../../../core/services/notifications-store.service';
import { PublicApi } from '../../../core/services/public-api.service';
import { problemMessage } from '../../../core/util/errors';
import { formatPrice, formatSalonDate, formatSalonDateTime, formatSalonTime, paidViaLabel, paymentSummary, todayInSalon } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';
import { PosHistory } from '../pos/pos-history';

type DialogKind = 'detail' | 'cancel' | 'complete' | 'reschedule';
export const STATUSES: AppointmentStatus[] = ['PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'NO_SHOW'];

@Component({
  selector: 'app-admin-appointments',
  imports: [ReactiveFormsModule, FormsModule, Alert, PosHistory],
  templateUrl: './admin-appointments.html',
})
export class AdminAppointments implements OnInit {
  /** Optional ?q=<reference> (bound from the route) so a notification can open the booking directly. */
  readonly q = input<string | undefined>();

  private readonly admin = inject(AdminApi);
  private readonly publicApi = inject(PublicApi);
  private readonly fb = inject(FormBuilder);
  private readonly alerts = inject(NotificationsStore);

  protected readonly statuses = STATUSES;
  protected readonly page = signal<Page<AdminAppointment> | null>(null);
  protected readonly pageIndex = signal(0);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly services = signal<ServiceItem[]>([]);
  protected readonly staff = signal<StaffMember[]>([]);
  protected readonly today = todayInSalon().iso;

  protected readonly filters = this.fb.nonNullable.group({ q: '', from: '', to: '', serviceId: '', staffId: '', status: '' });

  // dialog state
  protected readonly dialog = signal<{ kind: DialogKind; appt: AdminAppointment } | null>(null);
  protected readonly dialogBusy = signal(false);
  protected readonly dialogError = signal<string | null>(null);
  protected cancelReason = '';
  protected amountPaid: number | null = null;
  protected payMethod = 'CASH';
  protected rescheduleDate = '';
  protected rescheduleStaffId = '';
  protected readonly slots = signal<Slot[]>([]);
  protected readonly slotsMessage = signal<string | null>(null);
  protected slotChoice = '';

  constructor() {
    forkJoin({ s: this.admin.services(), st: this.admin.staff() }).subscribe({
      next: ({ s, st }) => { this.services.set(s); this.staff.set(st); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
    // A new alert (booking, cancellation, payment) means the list is out of date: refresh it without a manual reload.
    effect(() => { if (this.alerts.version() > 0) untracked(() => { if (!this.dialog()) this.load(); }); });
  }

  ngOnInit(): void {
    const q = this.q();
    if (q) this.filters.patchValue({ q });
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(null);
    const f = this.filters.getRawValue();
    this.admin.appointments({ ...f, status: f.status as AppointmentStatus | '', page: this.pageIndex(), size: 15 }).subscribe({
      next: (p) => { this.page.set(p); this.loading.set(false); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected search(): void { this.pageIndex.set(0); this.load(); }
  protected reset(): void { this.filters.reset(); this.search(); }
  protected goto(p: number): void { this.pageIndex.set(p); this.load(); }

  protected canAct(a: AdminAppointment): boolean { return a.status === 'PENDING' || a.status === 'CONFIRMED'; }

  protected confirm(a: AdminAppointment): void {
    this.run(this.admin.confirm(a.id), 'Appointment confirmed. The customer has been notified by SMS (if they opted in).');
  }
  protected noShow(a: AdminAppointment): void {
    if (confirm('Mark this appointment as a no-show?')) this.run(this.admin.noShow(a.id), 'Marked as no-show.');
  }

  private run(obs: ReturnType<AdminApi['confirm']>, message: string): void {
    this.error.set(null);
    this.notice.set(null);
    obs.subscribe({
      next: () => { this.notice.set(message); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected open(kind: DialogKind, appt: AdminAppointment): void {
    this.dialogError.set(null);
    this.cancelReason = '';
    this.amountPaid = appt.price;
    this.payMethod = 'CASH';
    this.rescheduleDate = '';
    this.rescheduleStaffId = appt.staffId;
    this.slots.set([]);
    this.slotsMessage.set(null);
    this.slotChoice = '';
    this.dialog.set({ kind, appt });
  }

  protected close(): void { this.dialog.set(null); }

  protected submitCancel(): void {
    const d = this.dialog();
    if (!d) return;
    this.finish(this.admin.cancel(d.appt.id, this.cancelReason.trim() || null), 'Appointment cancelled.');
  }

  protected submitComplete(): void {
    const d = this.dialog();
    if (!d) return;
    const alreadyPaid = d.appt.paymentStatus === 'PAID';
    const amount = !alreadyPaid && this.amountPaid && this.amountPaid > 0 ? this.amountPaid : null;
    this.finish(this.admin.complete(d.appt.id, amount, this.payMethod), 'Appointment marked completed.');
  }

  protected submitReschedule(): void {
    const d = this.dialog();
    if (!d || !this.slotChoice) { this.dialogError.set('Choose a date and time first.'); return; }
    this.finish(this.admin.reschedule(d.appt.id, this.slotChoice, this.rescheduleStaffId || null), 'Appointment rescheduled. The customer has been notified.');
  }

  protected loadSlots(): void {
    const d = this.dialog();
    if (!d || !this.rescheduleDate) return;
    this.slotChoice = '';
    this.slotsMessage.set(null);
    this.publicApi.availability(d.appt.serviceId, this.rescheduleStaffId || null, this.rescheduleDate).subscribe({
      next: (a) => { this.slots.set(a.slots); this.slotsMessage.set(a.slots.length ? null : a.message ?? 'No times available.'); },
      error: (e: unknown) => { this.slots.set([]); this.slotsMessage.set(problemMessage(e)); },
    });
  }

  private finish(obs: ReturnType<AdminApi['confirm']>, message: string): void {
    this.dialogBusy.set(true);
    this.dialogError.set(null);
    obs.subscribe({
      next: () => { this.dialogBusy.set(false); this.dialog.set(null); this.notice.set(message); this.load(); },
      error: (e: unknown) => { this.dialogBusy.set(false); this.dialogError.set(problemMessage(e)); },
    });
  }

  protected markRefunded(a: AdminAppointment): void {
    if (confirm('Have you already refunded ' + a.customerName + ' in Stripe? This records it here and removes the payment from revenue.')) {
      this.run(this.admin.markRefunded(a.id), 'Marked as refunded.');
    }
  }

  protected paymentText(a: AdminAppointment): string { return paymentSummary(a.paymentMethod, a.paymentStatus); }
  protected paidVia(v: string | null): string { return paidViaLabel(v); }
  protected cancelledBy(a: AdminAppointment): string { return a.cancelledBy === 'CUSTOMER' ? 'by customer' : a.cancelledBy === 'SYSTEM' ? 'payment timed out' : a.cancelledBy === 'ADMIN' ? 'by salon' : ''; }

  protected money(v: number | null): string { return v === null ? '—' : formatPrice(v); }
  protected when(iso: string): string { return formatSalonDateTime(iso); }
  protected fullDate(iso: string): string { return formatSalonDate(iso); }
  protected time(iso: string): string { return formatSalonTime(iso); }
}
