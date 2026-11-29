import { Component, DestroyRef, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AdminNotification } from '../../../core/models/api.models';
import { NotificationsStore } from '../../../core/services/notifications-store.service';
import { formatSalonDateTime } from '../../../core/util/format';

/** Alerts bell + pop-up for the salon owner (new bookings, customer cancellations, payments). */
@Component({
  selector: 'app-notification-bell',
  templateUrl: './notification-bell.html',
})
export class NotificationBell {
  protected readonly store = inject(NotificationsStore);
  private readonly router = inject(Router);
  protected readonly open = signal(false);

  constructor() { this.store.start(inject(DestroyRef)); }

  protected unread(): number { return this.store.feed()?.unreadCount ?? 0; }
  protected toggle(): void { this.open.update((o) => !o); }
  protected when(iso: string): string { return formatSalonDateTime(iso); }
  protected markAll(): void { this.store.markAll(); }

  protected openItem(n: AdminNotification): void {
    if (!n.read) this.store.markRead(n.id);
    this.open.set(false);
    this.store.dismissToast();
    void this.router.navigate(['/admin/appointments'], { queryParams: { q: n.referenceNumber ?? undefined } });
  }

  protected label(n: AdminNotification): string {
    switch (n.type) {
      case 'CUSTOMER_CANCELLED': return 'Customer cancelled';
      case 'CANCEL_REQUEST': return 'Cancellation requested';
      case 'PAYMENT_RECEIVED': return 'Payment received';
      case 'REFUND_DUE': return 'Refund due';
      case 'PAYMENT_MISMATCH': return 'Payment problem';
      default: return 'New booking';
    }
  }
}
