import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AppointmentView, CustomerNotification } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { PublicApi } from '../../core/services/public-api.service';
import { problemMessage } from '../../core/util/errors';
import { formatSalonDate, formatSalonTime, paymentSummary } from '../../core/util/format';
import { Alert } from '../../shared/components/alert';

/** Customer dashboard (after login): welcome, booking stats and recent activity. */
@Component({
  selector: 'app-account',
  imports: [RouterLink, FormsModule, Alert],
  template: `
    <section class="section">
      <div class="container" style="max-width:1000px">
        <div class="welcome card">
          <div>
            <h1 style="margin:0">Welcome back, {{ firstName() }}</h1>
            <p class="lead" style="margin:.3rem 0 0">You have <strong>{{ stats().active }}</strong> active appointment{{ stats().active === 1 ? '' : 's' }}.</p>
          </div>
          <div class="row"><a class="btn btn--primary" routerLink="/book">Book Appointment</a><button class="btn btn--outline" type="button" (click)="logout()">Log out</button></div>
        </div>

        @if (!hasPhone()) {
          <div class="card" style="padding:1.2rem 1.4rem;margin-top:1rem">
            <strong>Add your mobile number</strong>
            <p class="muted" style="margin:.3rem 0 .8rem">Your bookings appear here when they were made with this email and your mobile number.</p>
            <app-alert [message]="phoneError()" />
            <form class="row" (ngSubmit)="savePhone()">
              <input name="phone" [(ngModel)]="phone" type="tel" placeholder="(630) 555-0100" aria-label="Mobile number" style="max-width:240px">
              <button class="btn btn--primary btn--sm" type="submit" [disabled]="!phone.trim()">Save</button>
            </form>
          </div>
        }

        <div class="dash-grid">
          <div class="dash-stats">
            <div class="stat"><div class="stat__label">Total</div><div class="stat__value">{{ stats().total }}</div></div>
            <div class="stat"><div class="stat__label">Done</div><div class="stat__value">{{ stats().done }}</div></div>
            <div class="stat"><div class="stat__label">Active</div><div class="stat__value">{{ stats().active }}</div></div>
            <div class="stat"><div class="stat__label">Cancelled</div><div class="stat__value">{{ stats().cancelled }}</div></div>
          </div>

          <div>
          <div class="card" style="padding:0;margin-bottom:1.5rem">
            <div style="padding:1rem 1.4rem;border-bottom:1px solid var(--line)"><h2 style="margin:0;font-size:1.5rem">Notifications</h2></div>
            @for (n of notes(); track n.createdAt + n.type + n.referenceNumber) {
              <div class="notif"><strong>{{ noteTitle(n.type) }}</strong><p style="margin:.2rem 0">{{ n.message }}</p><small>{{ n.referenceNumber }} &middot; {{ ago(n.createdAt) }}</small></div>
            } @empty { <p class="muted" style="padding:1.2rem 1.4rem;margin:0">No notifications yet. You will get a message when your booking is received and confirmed, and a reminder 5 hours before your visit.</p> }
          </div>
          <div class="card" style="padding:0">
            <div class="row" style="justify-content:space-between;align-items:center;padding:1rem 1.4rem;border-bottom:1px solid var(--line)">
              <h2 style="margin:0;font-size:1.5rem">Recent Activity</h2>
              <a class="btn btn--outline btn--sm" routerLink="/appointment/lookup">Find / cancel a booking</a>
            </div>
            @if (error()) { <div class="alert alert--error" role="alert" style="margin:1rem">{{ error() }}</div> }
            @if (!loaded()) { <div class="spinner" role="status" aria-label="Loading" style="margin:2rem auto"></div> }
            @else if (!items().length) {
              <div class="center" style="padding:2.5rem 1rem">
                <h3 style="margin:0 0 .3rem">No activity found</h3>
                <p class="muted">Ready to start your beauty journey with us?</p>
                <a class="btn btn--primary" routerLink="/book">Start Booking</a>
              </div>
            } @else {
              @for (a of items(); track a.referenceNumber) {
                <article style="padding:1rem 1.4rem;border-bottom:1px solid var(--line)">
                  <div class="row" style="justify-content:space-between">
                    <strong>{{ a.serviceName }}</strong><span class="badge badge--{{ a.status }}">{{ a.status }}</span>
                  </div>
                  <p class="muted" style="margin:.3rem 0">{{ date(a.startsAt) }} at {{ time(a.startsAt) }} &middot; with {{ a.staffName }}</p>
                  <p class="muted" style="margin:0;font-size:.88rem">{{ a.referenceNumber }} &middot; {{ pay(a) }}</p>
                </article>
              }
            }
          </div>
          </div>
        </div>
      </div>
    </section>
  `,
  styles: ['.welcome { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 1rem; padding: 1.6rem 2rem; } .dash-grid { display: grid; grid-template-columns: 300px 1fr; gap: 1.5rem; margin-top: 1.5rem; align-items: start; } .dash-stats { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; } @media (max-width: 820px) { .dash-grid { grid-template-columns: 1fr; } }'],
})
export class Account {
  private readonly auth = inject(AuthService);
  private readonly api = inject(PublicApi);
  private readonly router = inject(Router);

  protected readonly items = signal<AppointmentView[]>([]);
  protected readonly loaded = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly phoneError = signal<string | null>(null);
  protected readonly hasPhone = computed(() => !!this.auth.user()?.phone);
  protected phone = '';

  protected readonly stats = computed(() => {
    const l = this.items();
    return {
      total: l.length,
      done: l.filter((a) => a.status === 'COMPLETED').length,
      active: l.filter((a) => a.status === 'PENDING' || a.status === 'CONFIRMED').length,
      cancelled: l.filter((a) => a.status === 'CANCELLED').length,
    };
  });

  protected readonly notes = signal<CustomerNotification[]>([]);

  constructor() { this.load(); }

  protected noteTitle(type: string): string {
    return ({ BOOKED: 'Booking received', CONFIRMED: 'Booking confirmed', RESCHEDULED: 'Booking rescheduled', CANCELLED: 'Booking cancelled', REMINDER: 'Reminder: your visit is coming up' } as Record<string, string>)[type] ?? 'Update';
  }
  protected ago(iso: string): string {
    const m = Math.round((Date.now() - new Date(iso).getTime()) / 60000);
    if (m < 1) return 'just now';
    if (m < 60) return m + ' min ago';
    if (m < 1440) return Math.round(m / 60) + ' h ago';
    return Math.round(m / 1440) + ' d ago';
  }

  private load(): void {
    this.api.myNotifications().subscribe({ next: (n) => this.notes.set(n), error: () => undefined });
    this.api.myAppointments().subscribe({
      next: (l) => { this.items.set(l); this.loaded.set(true); },
      error: (e: unknown) => { this.loaded.set(true); this.error.set(problemMessage(e)); },
    });
  }

  protected savePhone(): void {
    this.phoneError.set(null);
    this.api.setMyPhone(this.phone.trim()).subscribe({
      next: (u) => { this.auth.updateUser(u); this.loaded.set(false); this.load(); },
      error: (e: unknown) => this.phoneError.set(problemMessage(e, 'Enter a valid mobile number, e.g. (630) 555-0100.')),
    });
  }

  protected firstName(): string { return (this.auth.user()?.fullName ?? '').split(' ')[0]; }
  protected date(iso: string): string { return formatSalonDate(iso); }
  protected time(iso: string): string { return formatSalonTime(iso); }
  protected pay(a: AppointmentView): string { return paymentSummary(a.paymentMethod, a.paymentStatus); }
  protected logout(): void { this.auth.logout(); void this.router.navigateByUrl('/'); }
}
