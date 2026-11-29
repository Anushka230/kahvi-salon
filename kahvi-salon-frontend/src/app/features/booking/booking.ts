import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subscription, forkJoin } from 'rxjs';

import { Category, PaymentMethod, ServiceItem, Slot, StaffMember } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { RazorpayLauncher } from '../../core/services/razorpay.service';
import { Redirector } from '../../core/services/redirect.service';
import { PublicApi } from '../../core/services/public-api.service';
import { SalonStore } from '../../core/services/salon-store.service';
import { problemMessage } from '../../core/util/errors';
import { addDaysIso, formatDuration, formatIsoDay, paymentSummary, formatSalonDate, formatSalonTime, todayInSalon } from '../../core/util/format';
import { loadable } from '../../core/util/loadable';
import { saveLastBooking } from '../../core/util/storage';
import { phoneValidator } from '../../core/util/validators';
import { Alert } from '../../shared/components/alert';
import { Calendar } from '../../shared/components/calendar';
import { FieldError } from '../../shared/components/field-error';
import { PageHero } from '../../shared/components/page-hero';
import { Price } from '../../shared/components/price';

export const STEPS = ['Service', 'Specialist', 'Date & Time', 'Your Details'];

@Component({
  selector: 'app-booking',
  imports: [ReactiveFormsModule, RouterLink, PageHero, Alert, Calendar, FieldError, Price],
  templateUrl: './booking.html',
})
export class Booking {
  private readonly api = inject(PublicApi);
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly redirect = inject(Redirector);
  private readonly razorpay = inject(RazorpayLauncher);
  protected readonly store = inject(SalonStore);

  /** Optional ?service=<id> from the services page (bound via withComponentInputBinding). */
  readonly service = input<string | undefined>();
  /** Optional ?staff=<id> from the Our Team page. */
  readonly preferredStaff = input<string | undefined>(undefined, { alias: 'staff' });
  private readonly auth = inject(AuthService);

  protected readonly steps = STEPS;
  protected readonly step = signal(1);
  protected readonly catalog = loadable(forkJoin({ categories: this.api.categories(), services: this.api.services(), staff: this.api.staff() }));

  protected readonly selectedService = signal<ServiceItem | null>(null);
  protected readonly selectedStaffId = signal<string | null>(null); // null = any available specialist
  protected readonly selectedDate = signal<string | null>(null);
  protected readonly selectedSlot = signal<Slot | null>(null);
  protected readonly slots = signal<Slot[]>([]);
  protected readonly busySlots = signal<Slot[]>([]);
  /** Free and busy times together, in clock order, so customers see what is taken (busy ones cannot be picked). */
  protected readonly daySlots = computed(() => {
    const free = this.slots().map((s) => ({ ...s, busy: false }));
    const taken = this.busySlots().map((s) => ({ ...s, busy: true }));
    return [...free, ...taken].sort((a, b) => a.startsAt.localeCompare(b.startsAt));
  });
  protected readonly slotsLoading = signal(false);
  protected readonly slotsMessage = signal<string | null>(null);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  private slotSub?: Subscription;

  protected readonly form = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    phone: ['', [Validators.required, phoneValidator]],
    specialRequests: ['', [Validators.maxLength(1000)]],
    smsConsent: [false],
    paymentMethod: ['PAY_AT_SALON' as PaymentMethod],
  });

  // ---- calendar inputs (hints only; the server decides what is bookable)
  protected readonly today = computed(() => todayInSalon().iso);
  protected readonly maxDate = computed(() => addDaysIso(this.today(), this.store.settings()?.booking.maxAdvanceDays ?? 60));
  protected readonly closedWeekdays = computed(() => (this.store.hours()?.hours ?? []).filter((h) => h.closed).map((h) => h.dayOfWeek));
  protected readonly holidayDates = computed(() => this.store.holidays().map((h) => h.date));

  protected readonly canNext = computed(() => {
    switch (this.step()) {
      case 1: return this.selectedService() !== null;
      case 2: return true;
      case 3: return this.selectedDate() !== null && this.selectedSlot() !== null;
      default: return false;
    }
  });

  /** Online card payment is offered only when a gateway is configured AND the service has a real price (never a guessed one). */
  protected readonly onlineAvailable = computed(() => {
    const provider = this.store.settings()?.paymentsProvider ?? 'NONE';
    const price = this.selectedService()?.price;
    return provider !== 'NONE' && price !== null && price !== undefined && price > 0;
  });

  protected paymentLabel(): string {
    return paymentSummary(this.onlineAvailable() ? this.form.controls.paymentMethod.value : 'PAY_AT_SALON', 'UNPAID');
  }

  protected readonly staffName = computed(() => this.currentStaff()?.fullName ?? 'Any available specialist');
  private staffList: StaffMember[] = [];
  private currentStaff(): StaffMember | null { return this.staffList.find((s) => s.id === this.selectedStaffId()) ?? null; }

  constructor() {
    this.store.load();
    const me = this.auth.user();
    if (this.auth.isCustomer() && me) {   // logged-in customers don't retype their details
      this.form.patchValue({ fullName: me.fullName, email: me.email, phone: me.phone ?? '' });
    }
    effect(() => {
      const s = this.catalog();
      if (s.status !== 'ready') return;
      this.staffList = s.data.staff;
      const wantedStaff = this.preferredStaff();
      if (wantedStaff && this.selectedStaffId() === null && s.data.staff.some((x) => x.id === wantedStaff)) this.selectedStaffId.set(wantedStaff);
      const wanted = this.service();
      if (wanted && !this.selectedService()) {
        const match = s.data.services.find((x) => x.id === wanted);
        if (match) { this.selectedService.set(match); this.step.set(2); }
      }
    });
  }

  // ---- grouping for step 1
  protected grouped(categories: Category[], services: ServiceItem[]): { category: Category; services: ServiceItem[] }[] {
    return categories.map((category) => ({ category, services: services.filter((s) => s.categoryId === category.id) })).filter((g) => g.services.length);
  }

  protected chooseService(s: ServiceItem): void {
    this.selectedService.set(s);
    this.resetSchedule();
  }

  protected chooseStaff(id: string | null): void {
    this.selectedStaffId.set(id);
    this.resetSchedule();
  }

  private resetSchedule(): void {
    this.slotSub?.unsubscribe();
    this.selectedDate.set(null);
    this.selectedSlot.set(null);
    this.slots.set([]);
    this.busySlots.set([]);
    this.slotsMessage.set(null);
  }

  protected pickDate(iso: string): void {
    const svc = this.selectedService();
    if (!svc) return;
    this.selectedDate.set(iso);
    this.selectedSlot.set(null);
    this.loadSlots(svc.id, iso);
  }

  private loadSlots(serviceId: string, date: string): void {
    this.slotSub?.unsubscribe();
    this.slotsLoading.set(true);
    this.slotsMessage.set(null);
    this.slotSub = this.api.availability(serviceId, this.selectedStaffId(), date).subscribe({
      next: (a) => {
        this.slotsLoading.set(false);
        this.slots.set(a.slots);
        this.busySlots.set(a.busy ?? []);
        this.slotsMessage.set(a.slots.length ? null : a.message ?? 'No times are available on this day.');
      },
      error: (e: unknown) => {
        this.slotsLoading.set(false);
        this.slots.set([]);
        this.busySlots.set([]);
        this.slotsMessage.set(problemMessage(e));
      },
    });
  }

  protected next(): void { if (this.canNext()) this.step.update((s) => s + 1); }
  protected back(): void { this.error.set(null); this.step.update((s) => Math.max(1, s - 1)); }
  protected goTo(n: number): void { if (n < this.step()) this.step.set(n); }

  protected pickedDayLabel(): string { const d = this.selectedDate(); return d ? formatIsoDay(d) : ''; }
  protected duration(m: number): string { return formatDuration(m); }
  protected dateLabel(): string { const s = this.selectedSlot(); return s ? formatSalonDate(s.startsAt) : ''; }
  protected timeLabel(): string { const s = this.selectedSlot(); return s ? formatSalonTime(s.startsAt) : ''; }

  protected submit(): void {
    this.error.set(null);
    const svc = this.selectedService();
    const slot = this.selectedSlot();
    if (!svc || !slot) return;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const method: PaymentMethod = this.onlineAvailable() ? v.paymentMethod : 'PAY_AT_SALON';
    this.submitting.set(true);
    // Only identifiers and the chosen time are sent. Price, duration and status are decided by the server.
    this.api.book({
      serviceId: svc.id,
      staffId: this.selectedStaffId(),
      startsAt: slot.startsAt,
      fullName: v.fullName.trim(),
      email: v.email.trim(),
      phone: v.phone.trim(),
      specialRequests: v.specialRequests.trim() || null,
      smsConsent: v.smsConsent,
      paymentMethod: method,
    }).subscribe({
      next: (appointment) => {
        saveLastBooking({ appointment, phone: v.phone.trim() });
        if (method === 'ONLINE_CARD') {
          // The booking exists (slot held). Send the customer to the secure hosted payment page.
          this.api.checkout(appointment.referenceNumber, v.phone.trim()).subscribe({
            next: (r) => {
              if (r.provider === 'RAZORPAY') {
                const fallback = () => { this.submitting.set(false); void this.router.navigate(['/booking/confirmation'], { state: { appointment } }); };
                this.razorpay.open(r, appointment.referenceNumber, { name: v.fullName.trim(), email: v.email.trim(), phone: v.phone.trim() }).then(
                  (paid) => {
                    this.submitting.set(false);
                    void this.router.navigate(['/booking/confirmation'], paid ? { queryParams: { ref: appointment.referenceNumber, paid: 1 } } : { state: { appointment } });
                  },
                  fallback,
                );
              } else this.redirect.to(r.url as string);
            },
            error: () => { this.submitting.set(false); void this.router.navigate(['/booking/confirmation'], { state: { appointment } }); },
          });
          return;
        }
        this.submitting.set(false);
        void this.router.navigate(['/booking/confirmation'], { state: { appointment } });
      },
      error: (e: unknown) => {
        this.submitting.set(false);
        const status = (e as { status?: number }).status;
        if (status === 409 || status === 422) {
          // The slot vanished (someone else booked it, or rules changed): refresh the times and send the user back.
          this.error.set(problemMessage(e) + ' Please choose another time.');
          this.selectedSlot.set(null);
          this.step.set(3);
          const d = this.selectedDate();
          if (d) this.loadSlots(svc.id, d);
        } else {
          this.error.set(problemMessage(e));
        }
      },
    });
  }
}
