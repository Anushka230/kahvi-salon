import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AppointmentView } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';
import { SalonStore } from '../../core/services/salon-store.service';
import { RazorpayLauncher } from '../../core/services/razorpay.service';
import { Redirector } from '../../core/services/redirect.service';
import { problemMessage } from '../../core/util/errors';
import { readLastBooking, saveLastBooking } from '../../core/util/storage';
import { describeChange, pollAppointment } from '../../core/util/watch';
import { Alert } from '../../shared/components/alert';
import { AppointmentDetails } from '../../shared/components/appointment-details';

@Component({
  selector: 'app-confirmation',
  imports: [RouterLink, AppointmentDetails, Alert],
  templateUrl: './confirmation.html',
})
export class Confirmation {
  private readonly api = inject(PublicApi);
  private readonly redirect = inject(Redirector);
  private readonly razorpay = inject(RazorpayLauncher);
  private readonly store = inject(SalonStore);

  protected readonly appointment = signal<AppointmentView | null>(null);
  protected readonly checking = signal(false);
  protected readonly paying = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly changeNotice = signal<string | null>(null);
  protected readonly returnedPaid: boolean;
  protected readonly returnedCancelled: boolean;
  private readonly phone: string | null;

  constructor() {
    this.store.load();
    const fromNav = inject(Router).getCurrentNavigation()?.extras.state?.['appointment'] as AppointmentView | undefined;
    const q = inject(ActivatedRoute).snapshot.queryParamMap;
    const ref = q.get('ref');
    this.returnedPaid = q.get('paid') === '1';
    this.returnedCancelled = q.get('cancelled') === '1';

    const stored = readLastBooking();
    const match = stored && (!ref || stored.appointment.referenceNumber === ref) ? stored : null;
    this.phone = match?.phone ?? null;
    this.appointment.set(fromNav ?? match?.appointment ?? null);

    // Coming back from the payment page: re-read the booking from the server (the payment webhook can arrive a moment later).
    if (this.appointment() && this.phone && (this.returnedPaid || this.returnedCancelled)) {
      this.checking.set(this.returnedPaid);
      this.poll(this.returnedPaid ? 8 : 1);
    }

    // Keep this page current: confirmations, time changes and cancellations made by the salon show up without a reload.
    const current = this.appointment();
    if (current && this.phone) {
      pollAppointment(this.api, current.referenceNumber, this.phone).pipe(takeUntilDestroyed()).subscribe((next) => {
        const prev = this.appointment();
        if (prev) { const msg = describeChange(prev, next); if (msg) this.changeNotice.set(msg); }
        this.appointment.set(next);
        saveLastBooking({ appointment: next, phone: this.phone as string });
      });
    }
  }

  private poll(left: number): void {
    const a = this.appointment();
    if (!a || !this.phone) return;
    this.api.lookup(a.referenceNumber, this.phone).subscribe({
      next: (fresh) => {
        this.appointment.set(fresh);
        saveLastBooking({ appointment: fresh, phone: this.phone as string });
        if (this.returnedPaid && fresh.paymentStatus === 'UNPAID' && left > 1) setTimeout(() => this.poll(left - 1), 2000);
        else this.checking.set(false);
      },
      error: () => this.checking.set(false),
    });
  }

  protected firstName(): string { return (this.appointment()?.customerName ?? '').split(' ')[0]; }

  /** A pay-at-salon booking can still be paid online right after booking (when a gateway is connected and the service has a price). */
  protected canPayOnline(a: AppointmentView): boolean {
    const provider = this.store.settings()?.paymentsProvider ?? 'NONE';
    return provider !== 'NONE' && a.paymentMethod === 'PAY_AT_SALON' && a.paymentStatus === 'UNPAID'
      && (a.status === 'PENDING' || a.status === 'CONFIRMED') && !!a.estimatedPrice && a.estimatedPrice > 0 && !!this.phone;
  }

  protected needsPayment(a: AppointmentView): boolean {
    return a.paymentMethod === 'ONLINE_CARD' && a.paymentStatus === 'UNPAID' && (a.status === 'PENDING' || a.status === 'CONFIRMED');
  }

  protected payNow(): void {
    const a = this.appointment();
    if (!a || !this.phone) return;
    this.paying.set(true);
    this.error.set(null);
    this.api.checkout(a.referenceNumber, this.phone).subscribe({
      next: (r) => {
        if (r.provider === 'RAZORPAY') {
          this.razorpay.open(r, a.referenceNumber, { name: a.customerName, email: '', phone: this.phone as string }).then(
            (paid) => {
              this.paying.set(false);
              if (paid) { this.appointment.set(paid); saveLastBooking({ appointment: paid, phone: this.phone as string }); }
            },
            (e: unknown) => { this.paying.set(false); this.error.set(problemMessage(e)); },
          );
        } else this.redirect.to(r.url as string);
      },
      error: (e: unknown) => { this.paying.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected print(): void { window.print(); }
}
