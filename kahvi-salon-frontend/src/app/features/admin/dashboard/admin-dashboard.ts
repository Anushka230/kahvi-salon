import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../../core/services/admin-api.service';
import { formatPrice } from '../../../core/util/format';
import { loadable } from '../../../core/util/loadable';

@Component({
  selector: 'app-admin-dashboard',
  imports: [RouterLink],
  template: '<h1>Dashboard</h1>@if (state(); as s) {@if (s.status === \'loading\') { <div class="spinner" role="status" aria-label="Loading"></div> }@if (s.status === \'error\') { <div class="alert alert--error" role="alert">{{ s.message }}</div> }@if (s.status === \'ready\') {<div class="stat-grid"><div class="stat"><div class="stat__label">Total appointments</div><div class="stat__value">{{ s.data.totalAppointments }}</div></div><div class="stat"><div class="stat__label">Today</div><div class="stat__value">{{ s.data.todaysAppointments }}</div></div><div class="stat"><div class="stat__label">Upcoming</div><div class="stat__value">{{ s.data.upcomingAppointments }}</div></div><div class="stat"><div class="stat__label">Pending</div><div class="stat__value">{{ s.data.pendingAppointments }}</div></div><div class="stat"><div class="stat__label">Completed</div><div class="stat__value">{{ s.data.completedAppointments }}</div></div><div class="stat"><div class="stat__label">Cancelled</div><div class="stat__value">{{ s.data.cancelledAppointments }}</div></div><div class="stat"><div class="stat__label">No-shows</div><div class="stat__value">{{ s.data.noShowAppointments }}</div></div><div class="stat stat--accent"><div class="stat__label">Revenue</div><div class="stat__value">{{ money(s.data.revenue) }}</div></div></div><p class="muted mt-1">Revenue counts only payments recorded when you mark an appointment completed. It is never estimated from service prices.</p><p><a class="btn btn--dark btn--sm" routerLink="/admin/appointments">Manage appointments</a></p>}}',
})
export class AdminDashboard {
  protected readonly state = loadable(inject(AdminApi).dashboard());
  protected money(v: number): string { return formatPrice(v); }
}
