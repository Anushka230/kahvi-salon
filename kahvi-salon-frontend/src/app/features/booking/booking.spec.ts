import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { authInterceptor } from '../../core/interceptors/auth.interceptor';
import { errorInterceptor } from '../../core/interceptors/error.interceptor';
import { Redirector } from '../../core/services/redirect.service';
import { Booking } from './booking';

const CATEGORY = { id: 'c1', name: 'Haircuts', description: null, sortOrder: 1 };
const SERVICES = [
  { id: 's1', categoryId: 'c1', categoryName: 'Haircuts', name: "Men's Haircut", description: 'x', price: null, durationMinutes: 30, imageUrl: null, active: true, sortOrder: 1 },
  { id: 's2', categoryId: 'c1', categoryName: 'Haircuts', name: "Women's Haircut", description: 'y', price: 55, durationMinutes: 60, imageUrl: null, active: true, sortOrder: 2 },
];
const STAFF = [{ id: 'st1', fullName: 'Test Specialist', specialization: null, photoUrl: null, active: true, availability: [], breaks: [] }];
const settings = (provider: string) => ({
  contact: { name: 'Kahvi', address: 'addr', phone: '+1 (630) 759-3950', email: '' },
  booking: { maxAdvanceDays: 60, minNoticeHours: 2, bufferMinutes: 10, slotIntervalMinutes: 15, cancellationMinHoursBefore: 24, cancellationPolicyText: 'Please cancel 24h ahead.' },
  hoursVerified: false, timezone: 'America/Chicago', paymentsProvider: provider,
});
const HOURS = { verified: false, hours: [1, 2, 3, 4, 5, 6, 7].map((d) => ({ dayOfWeek: d, openTime: d === 7 ? null : '10:00:00', closeTime: d === 7 ? null : '20:00:00', closed: d === 7 })) };
const SLOTS = { date: 'x', open: true, message: null, slots: [{ startsAt: '2030-01-07T10:00:00-06:00', label: '10:00 AM' }, { startsAt: '2030-01-07T10:15:00-06:00', label: '10:15 AM' }] };
const BOOKED = (extra: object = {}) => ({
  referenceNumber: 'KH-ABCDEFGH', status: 'PENDING', serviceName: "Women's Haircut", staffName: 'Test Specialist', startsAt: '2030-01-07T10:00:00-06:00',
  endsAt: '2030-01-07T11:00:00-06:00', durationMinutes: 60, estimatedPrice: 55, customerName: 'Jane Doe', smsConsent: true, specialRequests: null,
  paymentMethod: 'PAY_AT_SALON', paymentStatus: 'UNPAID', ...extra,
});

describe('Booking wizard', () => {
  let f: ComponentFixture<Booking>;
  let el: HTMLElement;
  let http: HttpTestingController;
  let navigate: jasmine.Spy;
  let redirect: jasmine.Spy;

  const url = (suffix: string) => (r: { url: string }) => r.url.includes(suffix);
  const click = (sel: string) => { (el.querySelector(sel) as HTMLElement).click(); f.detectChanges(); };
  const clickText = (sel: string, text: string) => {
    (Array.from(el.querySelectorAll(sel)).find((e) => e.textContent!.includes(text)) as HTMLElement).click();
    f.detectChanges();
  };
  const type = (sel: string, v: string) => { const i = el.querySelector(sel) as HTMLInputElement; i.value = v; i.dispatchEvent(new Event('input')); f.detectChanges(); };
  const continueBtn = () => Array.from(el.querySelectorAll('button')).find((b) => b.textContent!.includes('Continue')) as HTMLButtonElement;

  function create(provider: string): void {
    TestBed.configureTestingModule({
      imports: [Booking],
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        { provide: Redirector, useValue: { to: (redirect = jasmine.createSpy('to')) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    f = TestBed.createComponent(Booking);
    el = f.nativeElement;
    f.detectChanges();
    http.expectOne(url('/settings/public')).flush(settings(provider));
    http.expectOne(url('/settings/business-hours')).flush(HOURS);
    http.expectOne(url('/settings/holidays')).flush([]);
    http.expectOne(url('/service-categories')).flush([CATEGORY]);
    http.expectOne((r) => r.url.endsWith('/services')).flush(SERVICES);
    http.expectOne((r) => r.url.endsWith('/staff')).flush(STAFF);
    f.detectChanges();
  }

  function toDateStep(service = "Men's Haircut") {
    clickText('.option-card', service);
    click('.wizard-nav .btn--dark');           // Continue -> specialist
    clickText('.option-card', 'Any available specialist');
    click('.wizard-nav .btn--dark');           // Continue -> date
  }

  function pickDayAndSlot(): TestRequest {
    const day = el.querySelector('.calendar__day:not([disabled])') as HTMLButtonElement;
    day.click();
    const req = http.expectOne(url('/appointments/availability'));
    req.flush(SLOTS);
    f.detectChanges();
    return req;
  }

  function toDetailsStep(service = "Men's Haircut") {
    toDateStep(service); pickDayAndSlot(); click('.slot'); click('.wizard-nav .btn--dark');
  }

  function fillDetails() {
    type('#b-name', 'Jane Doe'); type('#b-email', 'jane@example.com'); type('#b-phone', '(630) 555-0142');
  }

  afterEach(() => http.verify());

  describe('with online payments available', () => {
    beforeEach(() => create('MOCK'));

    it('starts on step 1 with Continue disabled until a service is chosen (service selection)', () => {
      expect(el.querySelectorAll('.option-card').length).toBe(2);
      expect(continueBtn().disabled).toBeTrue();
      clickText('.option-card', "Men's Haircut");
      expect(continueBtn().disabled).toBeFalse();
      expect(el.querySelector('.summary')!.textContent).toContain("Men's Haircut");
      expect(el.querySelector('.summary')!.textContent).toContain('Contact salon for pricing');
    });

    it('shows a real price only when the database has one', () => {
      clickText('.option-card', "Women's Haircut");
      expect(el.querySelector('.summary')!.textContent).toContain('$55.00');
    });

    it('advances through the steps and lets you go back', () => {
      clickText('.option-card', "Men's Haircut");
      click('.wizard-nav .btn--dark');
      expect(el.querySelector('h2')!.textContent).toContain('Choose a specialist');
      expect(el.querySelectorAll('.option-card').length).toBe(2); // any + 1 specialist
      clickText('button', 'Back');
      expect(el.querySelector('h2')!.textContent).toContain('Choose a service');
    });

    it('fetches times from the backend after a date is picked and requires a time to continue (date and time selection)', () => {
      toDateStep();
      expect(el.querySelector('h2')!.textContent).toContain('Pick a date');
      expect(el.querySelector('.calendar')).toBeTruthy();
      expect(continueBtn().disabled).toBeTrue();
      const req = pickDayAndSlot();
      expect(req.request.params.get('serviceId')).toBe('s1');
      expect(req.request.params.has('staffId')).toBeFalse(); // "any specialist"
      expect(Array.from(el.querySelectorAll('.slot')).map((s) => s.textContent!.trim())).toEqual(['10:00 AM', '10:15 AM']);
      expect(continueBtn().disabled).toBeTrue();
      click('.slot');
      expect(continueBtn().disabled).toBeFalse();
    });

    it('sends the chosen specialist id when a specific specialist is selected', () => {
      clickText('.option-card', "Men's Haircut");
      click('.wizard-nav .btn--dark');
      clickText('.option-card', 'Test Specialist');
      click('.wizard-nav .btn--dark');
      expect(pickDayAndSlot().request.params.get('staffId')).toBe('st1');
    });

    it('shows a message when a day has no times', () => {
      toDateStep();
      (el.querySelector('.calendar__day:not([disabled])') as HTMLButtonElement).click();
      http.expectOne(url('/appointments/availability')).flush({ date: 'x', open: true, message: 'No times are available on this day.', slots: [] });
      f.detectChanges();
      expect(el.querySelector('.slots')).toBeNull();
      expect(el.textContent).toContain('No times are available on this day.');
    });

    it('validates the details form before booking', () => {
      toDetailsStep();
      expect(el.querySelector('h2')!.textContent).toContain('Your details');
      click('button[type="submit"]');
      expect(el.querySelectorAll('.field__error').length).toBeGreaterThanOrEqual(3);
      http.expectNone((r) => r.method === 'POST');
    });

    it('books pay-at-the-salon with identifiers, time and payment choice only, then shows the confirmation page', () => {
      toDetailsStep();
      fillDetails();
      (el.querySelector('#b-sms') as HTMLInputElement).click();
      click('button[type="submit"]');
      const post = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments'));
      expect(Object.keys(post.request.body).sort()).toEqual(['email', 'fullName', 'paymentMethod', 'phone', 'serviceId', 'smsConsent', 'specialRequests', 'staffId', 'startsAt']);
      expect(post.request.body.serviceId).toBe('s1');
      expect(post.request.body.startsAt).toBe('2030-01-07T10:00:00-06:00');
      expect(post.request.body.smsConsent).toBeTrue();
      expect(post.request.body.paymentMethod).toBe('PAY_AT_SALON');
      post.flush(BOOKED({ serviceName: "Men's Haircut", estimatedPrice: null }), { status: 201, statusText: 'Created' });
      expect(navigate).toHaveBeenCalled();
      expect((navigate.calls.mostRecent().args[0] as string[])[0]).toBe('/booking/confirmation');
      expect(redirect).not.toHaveBeenCalled();
    });

    it('returns to the time step with a clear message when the slot was just taken (409)', () => {
      toDetailsStep();
      fillDetails();
      click('button[type="submit"]');
      http.expectOne((r) => r.method === 'POST').flush({ message: 'That time slot has just been taken. Please choose another.' }, { status: 409, statusText: 'Conflict' });
      f.detectChanges();
      http.expectOne(url('/appointments/availability')).flush(SLOTS); // times are refreshed automatically
      f.detectChanges();
      expect(el.querySelector('h2')!.textContent).toContain('Pick a date');
      expect(el.querySelector('.alert--error')!.textContent).toContain('just been taken');
      expect(navigate).not.toHaveBeenCalled();
    });

    // ---------------------------------------------------------------- payment choice
    it('does not offer online payment for a service without a listed price', () => {
      toDetailsStep("Men's Haircut");
      expect(el.querySelector('#pay-online')).toBeNull();
      expect(el.querySelector('.summary')!.textContent).toContain('Pay at the salon');
    });

    it('offers pay-at-salon (default) or pay-online for a priced service', () => {
      toDetailsStep("Women's Haircut");
      expect(el.querySelector('#pay-salon')).toBeTruthy();
      expect(el.querySelector('#pay-online')).toBeTruthy();
      expect((el.querySelector('#pay-salon') as HTMLInputElement).checked).toBeTrue();
      click('#pay-online');
      expect(el.querySelector('.summary')!.textContent).toContain('Awaiting online payment');
      expect(el.querySelector('button[type="submit"]')!.textContent).toContain('Confirm & pay');
    });

    it('books online, then sends the customer to the hosted checkout page', () => {
      toDetailsStep("Women's Haircut");
      fillDetails();
      click('#pay-online');
      click('button[type="submit"]');
      const post = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments'));
      expect(post.request.body.paymentMethod).toBe('ONLINE_CARD');
      expect(post.request.body.serviceId).toBe('s2');
      post.flush(BOOKED({ paymentMethod: 'ONLINE_CARD' }), { status: 201, statusText: 'Created' });

      const checkout = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments/KH-ABCDEFGH/checkout'));
      expect(checkout.request.body).toEqual({ phone: '(630) 555-0142' });   // the amount is decided by the server, not sent
      checkout.flush({ url: 'https://checkout.stripe.test/pay/cs_123' });
      expect(redirect).toHaveBeenCalledWith('https://checkout.stripe.test/pay/cs_123');
      expect(navigate).not.toHaveBeenCalled();
    });

    it('falls back to the confirmation page (with a pay-now button) if the checkout cannot be created', () => {
      toDetailsStep("Women's Haircut");
      fillDetails();
      click('#pay-online');
      click('button[type="submit"]');
      http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments')).flush(BOOKED({ paymentMethod: 'ONLINE_CARD' }), { status: 201, statusText: 'Created' });
      http.expectOne((r) => r.url.endsWith('/checkout')).flush({ message: 'down' }, { status: 502, statusText: 'Bad Gateway' });
      expect(redirect).not.toHaveBeenCalled();
      expect((navigate.calls.mostRecent().args[0] as string[])[0]).toBe('/booking/confirmation');
    });
  });

  describe('with online payments unavailable', () => {
    beforeEach(() => create('NONE'));

    it('only offers pay at the salon, even for priced services', () => {
      toDetailsStep("Women's Haircut");
      expect(el.querySelector('#pay-online')).toBeNull();
      fillDetails();
      click('button[type="submit"]');
      const post = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments'));
      expect(post.request.body.paymentMethod).toBe('PAY_AT_SALON');
      post.flush(BOOKED(), { status: 201, statusText: 'Created' });
    });
  });
});
