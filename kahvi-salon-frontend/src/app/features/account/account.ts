import { Component, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AppointmentView } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { PublicApi } from '../../core/services/public-api.service';
import { formatSalonDate, formatSalonTime, paymentSummary } from '../../core/util/format';
import { loadable } from '../../core/util/loadable';
import { PageHero } from '../../shared/components/page-hero';

@Component({
  selector: 'app-account',
  imports: [RouterLink, PageHero],
  template: `
    <app-page-hero eyebrow="My account" [title]="'Hello, ' + firstName()" subtitle="Your appointments, in one place." />
    <section class="section">
      <div class="container" style="max-width:760px">
        <div class="row" style="justify-content:space-between;align-items:center;margin-bottom:1rem">
          <h2 style="margin:0">My appointments</h2>
          <div class="row"><a class="btn btn--primary btn--sm" routerLink="/book">Book Appointment</a><button class="btn btn--outline btn--sm" type="button" (click)="logout()">Log out</button></div>
        </div>
        @if (appointments(); as s) {
          @if (s.status === 'loading') { <div class="spinner" role="status" aria-label="Loading"></div> }
          @if (s.status === 'error') { <div class="alert alert--error" role="alert">{{ s.message }}</div> }
          @if (s.status === 'ready') {
            @if (!s.data.length) {
              <p class="lead">No appointments yet. Bookings made with the same email and mobile number as this account appear here.</p>
            }
            @for (a of s.data; track a.referenceNumber) {
              <article class="card" style="padding:1.2rem 1.4rem;margin-bottom:.8rem">
                <div class="row" style="justify-content:space-between">
                  <strong>{{ a.serviceName }}</strong><span class="badge badge--{{ a.status }}">{{ a.status }}</span>
                </div>
                <p class="muted" style="margin:.3rem 0">{{ date(a.startsAt) }} at {{ time(a.startsAt) }} &middot; with {{ a.staffName }}</p>
                <p class="muted" style="margin:0;font-size:.88rem">{{ a.referenceNumber }} &middot; {{ pay(a) }}</p>
              </article>
            }
            <p class="muted" style="font-size:.9rem">To cancel or pay for a booking, use <a routerLink="/appointment/lookup">Find my appointment</a> with its reference number.</p>
          }
        }
      </div>
    </section>
  `,
})
export class Account {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly appointments = loadable(inject(PublicApi).myAppointments());
  protected firstName(): string { return (this.auth.user()?.fullName ?? '').split(' ')[0]; }
  protected date(iso: string): string { return formatSalonDate(iso); }
  protected time(iso: string): string { return formatSalonTime(iso); }
  protected pay(a: AppointmentView): string { return paymentSummary(a.paymentMethod, a.paymentStatus); }
  protected logout(): void { this.auth.logout(); void this.router.navigateByUrl('/'); }
}
