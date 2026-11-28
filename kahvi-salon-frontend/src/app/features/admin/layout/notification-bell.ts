import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';

import { AdminNotification, NotificationFeed } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { formatSalonDateTime } from '../../../core/util/format';

/** New-booking alerts for the owner. Polls every 30 s while the admin is open; the badge shows unread bookings. */
@Component({
  selector: 'app-notification-bell',
  template: '<div class="bell"><button type="button" class="bell__btn" (click)="toggle()" [attr.aria-expanded]="open()" aria-haspopup="dialog" aria-label="Notifications"><span aria-hidden="true">&#128276;</span> Alerts @if (unread() > 0) { <span class="bell__badge" [attr.aria-label]="unread() + \' unread\'">{{ unread() }}</span> }</button>@if (open()) {<div class="bell__panel" role="dialog" aria-label="Notifications"><div class="row" style="padding:.7rem 1rem;border-bottom:1px solid var(--line)"><strong>New bookings</strong><span class="spacer"></span>@if (unread() > 0) { <button type="button" class="link-btn" (click)="markAll()">Mark all read</button> }</div>@for (n of feed()?.items; track n.id) {<button type="button" class="bell__item" [class.is-unread]="!n.read" (click)="openItem(n)"><span>{{ n.message }}</span><small class="muted">{{ when(n.createdAt) }}</small></button>} @empty { <p class="muted" style="padding:1rem;margin:0">No notifications yet. New bookings will appear here.</p> }</div>}</div>',
})
export class NotificationBell {
  private readonly api = inject(AdminApi);
  private readonly router = inject(Router);

  protected readonly feed = signal<NotificationFeed | null>(null);
  protected readonly open = signal(false);

  constructor() {
    timer(0, 30_000)
      .pipe(
        switchMap(() => this.api.notifications().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((f) => {
        this.feed.set(f);
        document.title = (f.unreadCount > 0 ? '(' + f.unreadCount + ') ' : '') + 'Admin | Kahvi Hair Salon';
      });
  }

  protected unread(): number { return this.feed()?.unreadCount ?? 0; }
  protected toggle(): void { this.open.update((o) => !o); }
  protected when(iso: string): string { return formatSalonDateTime(iso); }

  protected openItem(n: AdminNotification): void {
    if (!n.read) this.api.markNotificationRead(n.id).subscribe({ next: () => this.refreshLocal(n.id) });
    this.open.set(false);
    void this.router.navigate(['/admin/appointments'], { queryParams: { q: n.referenceNumber ?? undefined } });
  }

  protected markAll(): void {
    this.api.markAllNotificationsRead().subscribe({
      next: () => this.feed.update((f) => (f ? { unreadCount: 0, items: f.items.map((i) => ({ ...i, read: true })) } : f)),
    });
  }

  private refreshLocal(id: string): void {
    this.feed.update((f) => (f ? { unreadCount: Math.max(0, f.unreadCount - 1), items: f.items.map((i) => (i.id === id ? { ...i, read: true } : i)) } : f));
  }
}
