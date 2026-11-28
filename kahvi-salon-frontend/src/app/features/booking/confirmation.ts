import { Component, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AppointmentView } from '../../core/models/api.models';
import { readLastBooking } from '../../core/util/storage';
import { AppointmentDetails } from '../../shared/components/appointment-details';

@Component({
  selector: 'app-confirmation',
  imports: [RouterLink, AppointmentDetails],
  template: '<section class="section"><div class="container--narrow">@if (appointment) {<div class="confirm-card fade-in"><div class="center"><div class="check-circle" aria-hidden="true">&#10003;</div><span class="eyebrow">Booking received</span><h1 style="font-size:2.6rem">Thank you, {{ firstName() }}!</h1><p class="lead">Your appointment request is in. Keep your reference number handy.</p><div class="confirm-card__ref" aria-label="Appointment reference number">{{ appointment.referenceNumber }}</div></div><app-appointment-details [a]="appointment" /><p class="muted">The salon will confirm your appointment shortly. @if (appointment.smsConsent) { You will receive text message updates. } To look this up later you will need your reference number and booking phone number.</p><div class="row no-print"><button class="btn btn--outline" type="button" (click)="print()">Print</button><a class="btn btn--primary" routerLink="/">Back to home</a><a class="btn btn--outline" routerLink="/appointment/lookup">Find my appointment</a></div></div>} @else {<div class="center"><h1>No recent booking</h1><p class="lead">Use your reference number and phone number to find an appointment.</p><a class="btn btn--primary" routerLink="/appointment/lookup">Find my appointment</a></div>}</div></section>',
})
export class Confirmation {
  protected readonly appointment: AppointmentView | null;

  constructor() {
    const fromNav = inject(Router).getCurrentNavigation()?.extras.state?.['appointment'] as AppointmentView | undefined;
    this.appointment = fromNav ?? readLastBooking()?.appointment ?? null;
  }

  protected firstName(): string { return (this.appointment?.customerName ?? '').split(' ')[0]; }
  protected print(): void { window.print(); }
}
