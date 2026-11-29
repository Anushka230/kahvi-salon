import { Component, DestroyRef, inject, signal } from '@angular/core';
import { Subscription } from 'rxjs';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { AppointmentView } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';
import { problemMessage } from '../../core/util/errors';
import { describeChange, pollAppointment } from '../../core/util/watch';
import { phoneValidator } from '../../core/util/validators';
import { Alert } from '../../shared/components/alert';
import { AppointmentDetails } from '../../shared/components/appointment-details';
import { FieldError } from '../../shared/components/field-error';
import { PageHero } from '../../shared/components/page-hero';

@Component({
  selector: 'app-lookup',
  imports: [ReactiveFormsModule, PageHero, Alert, FieldError, AppointmentDetails],
  template: '<app-page-hero eyebrow="Your booking" title="Find My Appointment" subtitle="Enter your reference number and the mobile number you booked with." /><section class="section"><div class="container--narrow"><form class="card" style="padding:2rem" [formGroup]="form" (ngSubmit)="find()" novalidate><app-alert [message]="error()" /><div class="form-grid"><div class="field"><label for="l-ref">Reference number</label><input id="l-ref" type="text" formControlName="reference" placeholder="KH-ABCD2345" autocapitalize="characters" [class.invalid]="form.controls.reference.invalid && form.controls.reference.touched"><app-field-error [control]="form.controls.reference" /></div><div class="field"><label for="l-phone">Mobile number</label><input id="l-phone" type="tel" formControlName="phone" [class.invalid]="form.controls.phone.invalid && form.controls.phone.touched"><app-field-error [control]="form.controls.phone" /></div></div><button class="btn btn--dark" type="submit" [disabled]="loading()">@if (loading()) { <span class="spinner spinner--inline"></span> } Find appointment</button></form>@if (appointment(); as a) {<div class="confirm-card mt-2"><app-alert kind="success" [message]="notice()" /><app-alert kind="info" [message]="changeNotice()" /><app-appointment-details [a]="a" />@if (a.status === \'PENDING\' || a.status === \'CONFIRMED\') {@if (!confirming()) { <button class="btn btn--danger btn--sm" type="button" (click)="confirming.set(true)">Cancel appointment</button> } @else {<div class="field"><label for="l-reason">Reason (optional)</label><input id="l-reason" type="text" #reason></div><div class="row"><button class="btn btn--danger btn--sm" type="button" [disabled]="loading()" (click)="cancel(reason.value)">Yes, cancel it</button><button class="btn btn--outline btn--sm" type="button" (click)="confirming.set(false)">Keep appointment</button></div>}}<p class="muted mt-1" style="font-size:.85rem">To change the time, please call the salon.</p></div>}</div></section>',
})
export class Lookup {
  private readonly api = inject(PublicApi);
  private readonly fb = inject(FormBuilder);

  protected readonly appointment = signal<AppointmentView | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly confirming = signal(false);
  protected readonly changeNotice = signal<string | null>(null);
  private watcher?: Subscription;

  constructor() { inject(DestroyRef).onDestroy(() => this.watcher?.unsubscribe()); }

  protected readonly form = this.fb.nonNullable.group({
    reference: ['', [Validators.required, Validators.minLength(6)]],
    phone: ['', [Validators.required, phoneValidator]],
  });

  protected find(): void {
    this.error.set(null);
    this.notice.set(null);
    this.appointment.set(null);
    this.changeNotice.set(null);
    this.watcher?.unsubscribe();
    this.confirming.set(false);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    this.loading.set(true);
    this.api.lookup(v.reference.trim(), v.phone.trim()).subscribe({
      next: (a) => { this.loading.set(false); this.appointment.set(a); this.watch(a); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  /** Keep the page current: if the salon confirms, reschedules or cancels, it updates here without a reload. */
  private watch(a: AppointmentView): void {
    this.watcher?.unsubscribe();
    this.watcher = pollAppointment(this.api, a.referenceNumber, this.form.controls.phone.value.trim()).subscribe((next) => {
      const prev = this.appointment();
      if (prev) { const msg = describeChange(prev, next); if (msg) this.changeNotice.set(msg); }
      this.appointment.set(next);
    });
  }

  protected cancel(reason: string): void {
    const a = this.appointment();
    if (!a) return;
    this.loading.set(true);
    this.error.set(null);
    this.api.cancel(a.referenceNumber, this.form.controls.phone.value.trim(), reason.trim() || null).subscribe({
      next: (res) => { this.loading.set(false); this.appointment.set(res); this.confirming.set(false); this.notice.set(res.paymentStatus === 'REFUND_DUE' ? 'Your appointment has been cancelled. The salon will refund your online payment.' : 'Your appointment has been cancelled.'); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); this.confirming.set(false); },
    });
  }
}
