import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { discardPeriodicTasks, fakeAsync, flush, TestBed, tick } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { AppointmentView } from '../../core/models/api.models';
import { Redirector } from '../../core/services/redirect.service';
import { saveLastBooking } from '../../core/util/storage';
import { Confirmation } from './confirmation';

const APPT = (extra: Partial<AppointmentView> = {}): AppointmentView => ({
  referenceNumber: 'KH-ABCDEFGH', status: 'PENDING', serviceName: "Women's Haircut", staffName: 'Test Specialist', startsAt: '2030-01-07T10:00:00-06:00',
  endsAt: '2030-01-07T11:00:00-06:00', durationMinutes: 60, estimatedPrice: 55, customerName: 'Jane Doe', smsConsent: true, specialRequests: null,
  paymentMethod: 'ONLINE_CARD', paymentStatus: 'UNPAID', ...extra,
});

describe('Confirmation page (payment)', () => {
  let redirect: jasmine.Spy;

  function setup(query: Record<string, string>, appointment: AppointmentView) {
    sessionStorage.clear();
    saveLastBooking({ appointment, phone: '(630) 555-0142' });
    TestBed.configureTestingModule({
      imports: [Confirmation],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } },
        { provide: Redirector, useValue: { to: (redirect = jasmine.createSpy('to')) } },
      ],
    });
    const f = TestBed.createComponent(Confirmation);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, http: TestBed.inject(HttpTestingController) };
  }

  it('shows "Complete your payment" and a pay button for an unpaid online booking, then redirects to checkout', () => {
    const { f, el, http } = setup({}, APPT());
    expect(el.textContent).toContain('Complete your payment');
    expect(el.textContent).toContain('Awaiting online payment');
    (Array.from(el.querySelectorAll('button')).find((b) => b.textContent!.includes('Pay now')) as HTMLButtonElement).click();
    const req = http.expectOne((r) => r.url.endsWith('/appointments/KH-ABCDEFGH/checkout'));
    expect(req.request.body).toEqual({ phone: '(630) 555-0142' });
    req.flush({ url: 'https://checkout.stripe.test/x' });
    f.detectChanges();
    expect(redirect).toHaveBeenCalledWith('https://checkout.stripe.test/x');
  });

  it('shows a normal thank-you (no pay button) for a pay-at-salon booking', () => {
    const { el } = setup({}, APPT({ paymentMethod: 'PAY_AT_SALON' }));
    expect(el.textContent).toContain('Thank you, Jane');
    expect(el.textContent).toContain('Pay at the salon');
    expect(Array.from(el.querySelectorAll('button')).some((b) => b.textContent!.includes('Pay now'))).toBeFalse();
  });

  it('after returning from the payment page, re-checks the booking until the payment shows as received', fakeAsync(() => {
    const { f, el, http } = setup({ ref: 'KH-ABCDEFGH', paid: '1' }, APPT());
    expect(el.textContent).toContain('Confirming your payment');
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT());   // webhook not processed yet
    tick(2000);
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT({ paymentStatus: 'PAID' }));
    f.detectChanges();
    expect(el.textContent).toContain('Paid online by card');
    expect(el.textContent).toContain('Booking & payment received');
    expect(el.textContent).not.toContain('Confirming your payment');
    expect(Array.from(el.querySelectorAll('button')).some((b) => b.textContent!.includes('Pay now'))).toBeFalse();
    discardPeriodicTasks();
    flush();
  }));

  it('explains an abandoned payment and offers to try again', () => {
    const { f, el, http } = setup({ ref: 'KH-ABCDEFGH', cancelled: '1' }, APPT());
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT());
    f.detectChanges();
    expect(el.textContent).toContain('Payment was not completed');
    expect(Array.from(el.querySelectorAll('button')).some((b) => b.textContent!.includes('Pay now'))).toBeTrue();
  });

  it('shows the confirmation from the salon by itself, without reloading the page', fakeAsync(() => {
    const { f, el, http } = setup({}, APPT({ paymentMethod: 'PAY_AT_SALON' }));
    expect(el.textContent).toContain('Waiting for the salon to confirm');
    tick(15000);
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT({ paymentMethod: 'PAY_AT_SALON', status: 'CONFIRMED' }));
    f.detectChanges();
    expect(el.textContent).toContain('the salon confirmed your appointment');
    expect(el.textContent).toContain('Confirmed by the salon');
    expect(el.querySelector('.status-steps li:nth-child(2)')!.classList).toContain('is-done');
    discardPeriodicTasks();
    flush();
  }));

  it('tells the customer when the salon cancels or moves their appointment', fakeAsync(() => {
    const { f, el, http } = setup({}, APPT({ paymentMethod: 'PAY_AT_SALON', status: 'CONFIRMED' }));
    tick(15000);
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT({ paymentMethod: 'PAY_AT_SALON', status: 'CONFIRMED', startsAt: '2030-01-08T11:30:00-06:00' }));
    f.detectChanges();
    expect(el.textContent).toContain('changed your appointment time');
    tick(15000);
    http.expectOne((r) => r.url.includes('/appointments/KH-ABCDEFGH')).flush(APPT({ paymentMethod: 'PAY_AT_SALON', status: 'CANCELLED', cancelledBy: 'ADMIN' }));
    f.detectChanges();
    expect(el.textContent).toContain('The salon cancelled this appointment');
    discardPeriodicTasks();
    flush();
  }));

  it('shows a cancelled booking as cancelled, without a pay button', () => {
    const { el } = setup({}, APPT({ status: 'CANCELLED' }));
    expect(el.textContent).toContain('This booking was cancelled');
    expect(Array.from(el.querySelectorAll('button')).some((b) => b.textContent!.includes('Pay now'))).toBeFalse();
  });
});
