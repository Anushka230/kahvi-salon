import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationBell } from './notification-bell';

@Component({
  selector: 'app-admin-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, NotificationBell],
  template: '<div class="admin-shell"><aside class="admin-side" [class.is-open]="open()"><div class="admin-side__bar"><a class="brand" routerLink="/admin/dashboard"><span class="brand__name">KAHVI</span><span class="brand__sub">Admin</span></a><button type="button" class="admin-toggle" (click)="open.set(!open())" [attr.aria-expanded]="open()" aria-controls="admin-menu">{{ open() ? "Close" : "Menu" }}</button></div><div class="admin-side__body" id="admin-menu" (click)="open.set(false)"><nav aria-label="Admin" style="display:contents"><a class="admin-link" routerLink="/admin/dashboard" routerLinkActive="active">Dashboard</a><a class="admin-link" routerLink="/admin/appointments" routerLinkActive="active">Appointments</a><a class="admin-link" routerLink="/admin/customers" routerLinkActive="active">Customers</a><a class="admin-link" routerLink="/admin/services" routerLinkActive="active">Services</a><a class="admin-link" routerLink="/admin/staff" routerLinkActive="active">Staff</a><a class="admin-link" routerLink="/admin/gallery" routerLinkActive="active">Gallery</a><a class="admin-link" routerLink="/admin/reviews" routerLinkActive="active">Reviews</a><a class="admin-link" routerLink="/admin/settings" routerLinkActive="active">Settings</a><a class="admin-link" routerLink="/admin/import" routerLinkActive="active">Excel Data Import</a><a class="admin-link" routerLink="/admin/activity" routerLinkActive="active">Activity</a><a class="admin-link" routerLink="/admin/inbox" routerLinkActive="active">Messages &amp; SMS</a></nav><div class="spacer"></div><app-notification-bell /><div style="padding:0 .6rem;font-size:.82rem"><div>{{ auth.user()?.fullName }}</div><a [href]="siteUrl" target="_blank" rel="noopener" style="color:var(--champagne)">View website</a> &middot; <button type="button" class="link-btn" style="color:var(--champagne)" (click)="logout()">Sign out</button></div></div></aside><main class="admin-main" id="admin-main"><router-outlet /></main></div>',
})
export class AdminLayout {
  protected readonly auth = inject(AuthService);
  protected readonly siteUrl = environment.customerUrl || '/';
  private readonly router = inject(Router);
  protected readonly open = signal(false);

  protected logout(): void {
    this.auth.logout();
    void this.router.navigate(['/admin/login']);
  }
}
