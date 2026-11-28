import { Component, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin } from 'rxjs';

import { Holiday } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { PublicApi } from '../../../core/services/public-api.service';
import { problemMessage } from '../../../core/util/errors';
import { DAY_NAMES, todayInSalon } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';

type Tab = 'hours' | 'holidays' | 'booking' | 'contact' | 'sms' | 'alerts' | 'payments';
const hhmm = (t: string | null | undefined): string => (t ? t.slice(0, 5) : '');

@Component({
  selector: 'app-admin-settings',
  imports: [ReactiveFormsModule, Alert],
  templateUrl: './admin-settings.html',
})
export class AdminSettings {
  private readonly api = inject(AdminApi);
  private readonly publicApi = inject(PublicApi);
  private readonly fb = inject(FormBuilder);

  protected readonly days = DAY_NAMES;
  protected readonly tab = signal<Tab>('hours');
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly provider = signal('');
  protected readonly paymentsProvider = signal('');
  protected readonly holidays = signal<Holiday[]>([]);
  protected readonly today = todayInSalon().iso;

  protected readonly hoursForm = this.fb.group({
    verified: this.fb.nonNullable.control(false),
    days: this.fb.array(DAY_NAMES.map(() => this.fb.nonNullable.group({ closed: false, open: '10:00', close: '18:00' }))),
  });
  protected readonly holidayForm = this.fb.nonNullable.group({ date: ['', Validators.required], name: ['', [Validators.required, Validators.maxLength(150)]] });
  protected readonly bookingForm = this.fb.nonNullable.group({
    maxAdvanceDays: [60, [Validators.required, Validators.min(1), Validators.max(365)]],
    minNoticeHours: [2, [Validators.required, Validators.min(0), Validators.max(168)]],
    bufferMinutes: [10, [Validators.required, Validators.min(0), Validators.max(120)]],
    slotIntervalMinutes: [15, [Validators.required, Validators.min(5), Validators.max(120)]],
    cancellationMinHoursBefore: [24, [Validators.required, Validators.min(0), Validators.max(168)]],
    cancellationPolicyText: ['', Validators.maxLength(500)],
  });
  protected readonly contactForm = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    address: ['', [Validators.required, Validators.maxLength(255)]],
    phone: ['', [Validators.required, Validators.maxLength(40)]],
    email: ['', [Validators.email, Validators.maxLength(255)]],
  });
  protected readonly alertForm = this.fb.nonNullable.group({ enabled: true, phone: ['', Validators.maxLength(30)] });
  protected readonly smsForm = this.fb.nonNullable.group({
    enabled: true,
    reminderHours: [24, [Validators.required, Validators.min(1), Validators.max(168)]],
  });

  constructor() {
    forkJoin({
      h: this.api.businessHours(), hol: this.api.holidays(), b: this.api.bookingSettings(), c: this.api.contactSettings(), s: this.api.smsSettings(), al: this.api.notifySettings(), ps: this.publicApi.settings(),
    }).subscribe({
      next: ({ h, hol, b, c, s, al, ps }) => {
        this.paymentsProvider.set(ps.paymentsProvider);
        this.alertForm.patchValue({ enabled: al.enabled, phone: al.phone });
        this.hoursForm.controls.verified.setValue(h.verified);
        (this.hoursForm.controls.days as FormArray).controls.forEach((row, i) => {
          const d = h.hours.find((x) => x.dayOfWeek === i + 1);
          row.patchValue({ closed: d?.closed ?? true, open: hhmm(d?.openTime) || '10:00', close: hhmm(d?.closeTime) || '18:00' });
        });
        this.holidays.set(hol);
        this.bookingForm.patchValue(b);
        this.contactForm.patchValue(c);
        this.smsForm.patchValue({ enabled: s.enabled, reminderHours: s.reminderHours });
        this.provider.set(s.provider ?? '');
      },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected get dayRows(): FormArray { return this.hoursForm.controls.days as FormArray; }

  private ok(msg: string): void { this.error.set(null); this.notice.set(msg); }
  private fail(e: unknown): void { this.notice.set(null); this.error.set(problemMessage(e)); }

  protected saveHours(): void {
    const v = this.hoursForm.getRawValue();
    const rows = (v.days as { closed: boolean; open: string; close: string }[]);
    for (let i = 0; i < rows.length; i++) {
      if (!rows[i].closed && (!rows[i].open || !rows[i].close || rows[i].open >= rows[i].close)) {
        this.fail({ message: DAY_NAMES[i] + ': opening time must be before closing time.' });
        return;
      }
    }
    this.api.saveBusinessHours({
      verified: v.verified,
      hours: rows.map((r, i) => ({ dayOfWeek: i + 1, closed: r.closed, openTime: r.closed ? null : r.open, closeTime: r.closed ? null : r.close })),
    }).subscribe({ next: () => this.ok('Opening hours saved.'), error: (e: unknown) => this.fail(e) });
  }

  protected addHoliday(): void {
    if (this.holidayForm.invalid) { this.holidayForm.markAllAsTouched(); return; }
    const v = this.holidayForm.getRawValue();
    this.api.addHoliday(v.date, v.name.trim()).subscribe({
      next: () => { this.holidayForm.reset(); this.ok('Holiday added. That day is now closed for booking.'); this.reloadHolidays(); },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected removeHoliday(h: Holiday): void {
    this.api.deleteHoliday(h.id).subscribe({ next: () => { this.ok('Holiday removed.'); this.reloadHolidays(); }, error: (e: unknown) => this.fail(e) });
  }

  private reloadHolidays(): void { this.api.holidays().subscribe((h) => this.holidays.set(h)); }

  protected saveBooking(): void {
    if (this.bookingForm.invalid) { this.bookingForm.markAllAsTouched(); return; }
    this.api.saveBookingSettings(this.bookingForm.getRawValue()).subscribe({ next: () => this.ok('Booking rules saved.'), error: (e: unknown) => this.fail(e) });
  }

  protected saveContact(): void {
    if (this.contactForm.invalid) { this.contactForm.markAllAsTouched(); return; }
    this.api.saveContactSettings(this.contactForm.getRawValue()).subscribe({ next: () => this.ok('Contact details saved.'), error: (e: unknown) => this.fail(e) });
  }

  protected saveAlerts(): void {
    if (this.alertForm.invalid) { this.alertForm.markAllAsTouched(); return; }
    this.api.saveNotifySettings(this.alertForm.getRawValue()).subscribe({
      next: (r) => { this.alertForm.patchValue({ enabled: r.enabled, phone: r.phone }); this.ok('Alert settings saved.'); },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected saveSms(): void {
    if (this.smsForm.invalid) { this.smsForm.markAllAsTouched(); return; }
    this.api.saveSmsSettings(this.smsForm.getRawValue()).subscribe({ next: (s) => { this.provider.set(s.provider ?? ''); this.ok('SMS settings saved.'); }, error: (e: unknown) => this.fail(e) });
  }
}
