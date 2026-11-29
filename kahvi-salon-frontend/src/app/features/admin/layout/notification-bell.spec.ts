import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { discardPeriodicTasks, fakeAsync, flush, TestBed, tick } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { ALERT_POLL_MS } from '../../../core/services/notifications-store.service';
import { NotificationBell } from './notification-bell';

const N1 = { id: 'n1', type: 'NEW_BOOKING', message: 'New booking KH-AAAA1111: Jane Doe, Blowout, Mon Dec 7 at 10:00 AM. Tel +16305550142.', appointmentId: 'a1', referenceNumber: 'KH-AAAA1111', read: false, createdAt: '2026-12-01T16:00:00Z' };
const N2 = { id: 'n2', type: 'NEW_BOOKING', message: 'New booking KH-BBBB2222: Sam Smith, Perm, Tue Dec 8 at 11:00 AM. Tel +16305550143.', appointmentId: 'a2', referenceNumber: 'KH-BBBB2222', read: false, createdAt: '2026-12-01T17:00:00Z' };
const FEED = { unreadCount: 2, items: [N1, N2] };

describe('NotificationBell (new-booking and cancellation alerts)', () => {
  function setup() {
    TestBed.configureTestingModule({ imports: [NotificationBell], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const f = TestBed.createComponent(NotificationBell);
    f.detectChanges();
    tick(0);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne((r) => r.url.endsWith('/admin/notifications')).flush(FEED);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, http };
  }

  it('shows the unread count and lists alerts when opened', fakeAsync(() => {
    const { f, el } = setup();
    expect(el.querySelector('.bell__badge')!.textContent).toContain('2');
    expect(el.querySelector('.toast')).toBeNull();   // alerts that already existed do not pop up
    (el.querySelector('.bell__btn') as HTMLButtonElement).click();
    f.detectChanges();
    const items = Array.from(el.querySelectorAll('.bell__item')).map((i) => i.textContent);
    expect(items.length).toBe(2);
    expect(items[0]).toContain('Jane Doe');
    discardPeriodicTasks();
  }));

  it('marks everything read', fakeAsync(() => {
    const { f, el, http } = setup();
    (el.querySelector('.bell__btn') as HTMLButtonElement).click();
    f.detectChanges();
    (Array.from(el.querySelectorAll('button')).find((b) => b.textContent!.includes('Mark all read')) as HTMLButtonElement).click();
    http.expectOne((r) => r.url.endsWith('/notifications/read-all') && r.method === 'PUT').flush(null, { status: 204, statusText: 'No Content' });
    f.detectChanges();
    expect(el.querySelector('.bell__badge')).toBeNull();
    discardPeriodicTasks();
  }));

  it('opens the booking in the appointments list and marks that alert read', fakeAsync(() => {
    const { f, el, http } = setup();
    const nav = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    (el.querySelector('.bell__btn') as HTMLButtonElement).click();
    f.detectChanges();
    (el.querySelector('.bell__item') as HTMLButtonElement).click();
    http.expectOne((r) => r.url.endsWith('/notifications/n1/read') && r.method === 'PUT').flush(null, { status: 204, statusText: 'No Content' });
    expect(nav).toHaveBeenCalledWith(['/admin/appointments'], { queryParams: { q: 'KH-AAAA1111' } });
    f.detectChanges();
    expect(el.querySelector('.bell__badge')!.textContent).toContain('1');
    discardPeriodicTasks();
    flush();
  }));

  it('pops up a notification (and bumps the unread badge) when a customer cancels while the dashboard is open', fakeAsync(() => {
    const { f, el, http } = setup();
    const cancelled = { id: 'n3', type: 'CUSTOMER_CANCELLED', message: 'Cancelled by customer KH-AAAA1111: Jane Doe, Blowout, Mon Dec 7 at 10:00 AM.', appointmentId: 'a1', referenceNumber: 'KH-AAAA1111', read: false, createdAt: '2026-12-01T18:00:00Z' };
    tick(ALERT_POLL_MS);
    http.expectOne((r) => r.url.endsWith('/admin/notifications')).flush({ unreadCount: 3, items: [cancelled, N1, N2] });
    f.detectChanges();
    const toast = el.querySelector('.toast')!;
    expect(toast.textContent).toContain('Customer cancelled');
    expect(toast.textContent).toContain('Jane Doe');
    expect(el.querySelector('.bell__badge')!.textContent).toContain('3');
    (Array.from(toast.querySelectorAll('button')).find((b) => b.textContent!.includes('Dismiss')) as HTMLButtonElement).click();
    f.detectChanges();
    expect(el.querySelector('.toast')).toBeNull();
    discardPeriodicTasks();
    flush();
  }));
});
