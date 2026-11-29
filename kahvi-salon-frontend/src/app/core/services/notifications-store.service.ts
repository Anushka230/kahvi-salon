import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';

import { AdminNotification, NotificationFeed } from '../models/api.models';
import { AdminApi } from './admin-api.service';

/** How often the merchant dashboard checks for new alerts while it is open. */
export const ALERT_POLL_MS = 15_000;

/**
 * Owner alerts (new booking, customer cancelled, payment...). One poller shared by the bell, the pop-up and the list pages:
 * when something NEW arrives it raises a pop-up, beeps, updates the tab title and bumps {@link version} so open lists refresh themselves.
 */
@Injectable({ providedIn: 'root' })
export class NotificationsStore {
  private readonly api = inject(AdminApi);

  readonly feed = signal<NotificationFeed | null>(null);
  /** The newest alert that arrived while the dashboard was open (shown as a pop-up for a few seconds). */
  readonly toast = signal<AdminNotification | null>(null);
  /** Increases every time new alerts arrive; list pages watch it and reload. */
  readonly version = signal(0);

  private started = false;
  private known: Set<string> | null = null;   // null until the first load, so existing alerts do not pop up
  private toastTimer?: ReturnType<typeof setTimeout>;

  start(destroyRef: DestroyRef): void {
    if (this.started) return;
    this.started = true;
    destroyRef.onDestroy(() => { this.started = false; this.known = null; clearTimeout(this.toastTimer); });
    timer(0, ALERT_POLL_MS)
      .pipe(switchMap(() => this.api.notifications().pipe(catchError(() => EMPTY))), takeUntilDestroyed(destroyRef))
      .subscribe((f) => this.apply(f));
  }

  private apply(f: NotificationFeed): void {
    const fresh = this.known ? f.items.filter((i) => !this.known!.has(i.id)) : [];
    this.known = new Set(f.items.map((i) => i.id));
    this.feed.set(f);
    document.title = (f.unreadCount > 0 ? '(' + f.unreadCount + ') ' : '') + 'Merchant | Kahvi Beauty Salon';
    if (fresh.length) {
      this.version.update((v) => v + 1);
      this.showToast(fresh[0]);
      this.beep();
    }
  }

  showToast(n: AdminNotification): void {
    this.toast.set(n);
    clearTimeout(this.toastTimer);
    this.toastTimer = setTimeout(() => this.toast.set(null), 10_000);
  }

  dismissToast(): void { clearTimeout(this.toastTimer); this.toast.set(null); }

  markRead(id: string): void {
    this.api.markNotificationRead(id).subscribe({
      next: () => this.feed.update((f) => (f ? { unreadCount: Math.max(0, f.unreadCount - (f.items.find((i) => i.id === id && !i.read) ? 1 : 0)), items: f.items.map((i) => (i.id === id ? { ...i, read: true } : i)) } : f)),
    });
  }

  markAll(): void {
    this.api.markAllNotificationsRead().subscribe({
      next: () => this.feed.update((f) => (f ? { unreadCount: 0, items: f.items.map((i) => ({ ...i, read: true })) } : f)),
    });
  }

  private beep(): void {
    try {
      const Ctx = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!Ctx) return;
      const ctx = new Ctx();
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.frequency.value = 880;
      gain.gain.value = 0.04;
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.18);
      setTimeout(() => void ctx.close(), 400);
    } catch { /* audio not allowed yet: the pop-up and badge still show */ }
  }
}
