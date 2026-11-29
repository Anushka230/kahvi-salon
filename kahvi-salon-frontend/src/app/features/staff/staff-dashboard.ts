import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { environment } from '../../../environments/environment';
import { StaffDay, StaffMe, StaffSummary } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { StaffApi } from '../../core/services/staff-api.service';
import { problemMessage } from '../../core/util/errors';
import { formatClock, formatPrice, todayInSalon } from '../../core/util/format';

/** Staff dashboard: a specialist's own appointments and earnings. */
@Component({
  selector: 'app-staff-dashboard',
  imports: [FormsModule],
  template: `
    <header class="staff-top">
      <div class="brand"><span class="brand__name">KAHVI</span><span class="brand__sub">Staff</span></div>
      <div class="staff-top__right">
        @if (me(); as m) { <span>{{ m.fullName }}@if (m.specialization) { <small class="muted"> &middot; {{ m.specialization }}</small> }</span> }
        <button class="btn btn--outline btn--sm" type="button" (click)="logout()">Sign out</button>
      </div>
    </header>
    <main class="staff-main">
      @if (error()) { <div class="alert alert--error" role="alert">{{ error() }}</div> }
      @if (me() && !me()!.linked) {
        <div class="alert alert--info" role="status">Your login is not linked to a specialist yet. Ask the salon owner to link it, then your appointments and earnings will appear here.</div>
      }
      <h1>Welcome{{ me() ? ', ' + first(me()!.fullName) : '' }}</h1>
      @if (summary(); as s) {
        <div class="stat-grid">
          <div class="stat"><div class="stat__label">Today</div><div class="stat__value">{{ s.todayBookings }}</div></div>
          <div class="stat"><div class="stat__label">Upcoming</div><div class="stat__value">{{ s.upcomingBookings }}</div></div>
          <div class="stat"><div class="stat__label">This month</div><div class="stat__value">{{ s.monthBookings }}</div></div>
          <div class="stat"><div class="stat__label">Completed</div><div class="stat__value">{{ s.monthCompleted }}</div></div>
          <div class="stat stat--accent"><div class="stat__label">Today's earnings</div><div class="stat__value">{{ money(s.todayEarnings) }}</div></div>
          <div class="stat stat--accent"><div class="stat__label">Month earnings</div><div class="stat__value">{{ money(s.monthEarnings) }}</div></div>
        </div>
        <p class="muted mt-1">Earnings are payments recorded on your appointments.</p>
      }
      <section class="panel mt-2">
        <div class="staff-row"><h2 style="margin:0">My appointments</h2>
          <input type="date" [ngModel]="date()" (ngModelChange)="pick($event)" aria-label="Date"></div>
        @if (day(); as d) {
          <p class="muted">{{ d.total }} booking{{ d.total === 1 ? '' : 's' }}, {{ d.completed }} completed, {{ money(d.earnings) }} collected.</p>
          @if (d.rows.length) {
            <div class="table-wrap"><table class="data">
              <thead><tr><th>Time</th><th>Customer / call</th><th>Service</th><th>Status</th><th>Paid</th></tr></thead>
              <tbody>
                @for (r of d.rows; track r.reference) {
                  <tr>
                    <td>{{ clock(r.time) }}</td>
                    <td>{{ r.customerName }}<br><a [href]="tel(r.phone)">&#9990; {{ r.phone }}</a></td>
                    <td>{{ r.service }}</td>
                    <td><span class="badge badge--{{ r.status }}">{{ r.status }}</span></td>
                    <td>{{ r.paid ? money(r.paid) : '-' }}</td>
                  </tr>
                }
              </tbody>
            </table></div>
          } @else { <p class="muted">No appointments on this day.</p> }
        }
      </section>
    </main>
  `,
  styles: ['.staff-top { display: flex; justify-content: space-between; align-items: center; padding: 1rem 2rem; background: var(--brown); color: #fff; } .staff-top__right { display: flex; gap: 1rem; align-items: center; } .staff-top .btn { color: #fff; border-color: #fff; } .staff-main { max-width: 1000px; margin: 0 auto; padding: 2rem 1rem; } .staff-row { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: .6rem; margin-bottom: .6rem; }'],
})
export class StaffDashboard {
  private readonly api = inject(StaffApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly me = signal<StaffMe | null>(null);
  protected readonly summary = signal<StaffSummary | null>(null);
  protected readonly day = signal<StaffDay | null>(null);
  protected readonly date = signal(todayInSalon().iso);
  protected readonly error = signal<string | null>(null);

  constructor() {
    const fail = (e: unknown) => this.error.set(problemMessage(e));
    this.api.me().subscribe({ next: (m) => this.me.set(m), error: fail });
    this.api.summary().subscribe({ next: (s) => this.summary.set(s), error: fail });
    this.pick(this.date());
  }

  protected pick(d: string): void {
    this.date.set(d);
    this.api.day(d).subscribe({ next: (x) => this.day.set(x), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected first(n: string): string { return n.split(' ')[0]; }
  protected money(v: number): string { return formatPrice(v ?? 0); }
  protected clock(t: string): string { return formatClock(t); }
  protected tel(p: string): string { return 'tel:' + p.replace(/[^+\d]/g, ''); }
  protected logout(): void {
    this.auth.logout();
    void this.router.navigate(['/admin/login']);
  }
}
