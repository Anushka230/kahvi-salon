import { withInterceptors } from '@angular/common/http';
import { authInterceptor } from '../../core/interceptors/auth.interceptor';
import { errorInterceptor } from '../../core/interceptors/error.interceptor';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Booking } from './booking';

const CATEGORY = { id: 'c1', name: 'Haircuts', description: null, sortOrder: 1 };
const SERVICES = [
  { id: 's1', categoryId: 'c1', categoryName: 'Haircuts', name: "Men's Haircut", description: 'x', price: null, durationMinutes: 30, imageUrl: null, active: true, sortOrder: 1 },
  { id: 's2', categoryId: 'c1', categoryName: 'Haircuts', name: "Women's Haircut", description: 'y', price: 55, durationMinutes: 60, imageUrl: null, active: true, sortOrder: 2 },
];
const STAFF = [{ id: 'st1', fullName: 'Test Stylist', specialization: null, photoUrl: null, active: true, availability: [], breaks: [] }];
const SETTINGS = {
  contact: { name: 'Kahvi', address: 'addr', phone: '+1 (630) 759-3950', email: '' },
  booking: { maxAdvanceDays: 60, minNoticeHours: 2, bufferMinutes: 10, slotIntervalMinutes: 15, cancellationMinHoursBefore: 24, cancellationPolicyText: 'Please cancel 24h ahead.' },
  hoursVerified: false, timezone: 'America/Chicago',
};
const HOURS = { verified: false, hours: [1, 2, 3, 4, 5, 6, 7].map((d) => ({ dayOfWeek: d, openTime: d === 7 ? null : '10:00:00', closeTime: d === 7 ? null : '20:00:00', closed: d === 7 })) };
const SLOTS = { date: 'x', open: true, message: null, slots: [{ startsAt: '2030-01-07T10:00:00-06:00', label: '10:00 AM' }, { startsAt: '2030-01-07T10:15:00-06:00', label: '10:15 AM' }] };

describe('Booking wizard', () => {
  let f: ComponentFixture<Booking>;
  let el: HTMLElement;
  let http: HttpTestingController;
  let navigate: jasmine.Spy;

  const url = (suffix: string) => (r: { url: string }) => r.url.includes(suffix);
  const click = (sel: string) => { (el.querySelector(sel) as HTMLElement).click(); f.detectChanges(); };
  const clickText = (sel: string, text: string) => {
    (Array.from(el.querySelectorAll(sel)).find((e) => e.textContent!.includes(text)) as HTMLElement).click();
    f.detectChanges();
  };
  const type = (sel: string, v: string) => { const i = el.querySelector(sel) as HTMLInputElement; i.value = v; i.dispatchEvent(new Event('input')); f.detectChanges(); };
  const continueBtn = () => Array.from(el.querySelectorAll('button')).find((b) => b.textContent!.includes('Continue')) as HTMLButtonElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [Booking], providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    f = TestBed.createComponent(Booking);
    el = f.nativeElement;
    f.detectChanges();
    http.expectOne(url('/settings/public')).flush(SETTINGS);
    http.expectOne(url('/settings/business-hours')).flush(HOURS);
    http.expectOne(url('/settings/holidays')).flush([]);
    http.expectOne(url('/service-categories')).flush([CATEGORY]);
    http.expectOne((r) => r.url.endsWith('/services')).flush(SERVICES);
    http.expectOne((r) => r.url.endsWith('/staff')).flush(STAFF);
    f.detectChanges();
  });

  afterEach(() => http.verify());

  function toDateStep() {
    clickText('.option-card', "Men's Haircut");
    click('.wizard-nav .btn--dark');           // Continue -> stylist
    clickText('.option-card', 'Any available stylist');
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
    expect(el.querySelector('h2')!.textContent).toContain('Choose a stylist');
    expect(el.querySelectorAll('.option-card').length).toBe(2); // any + 1 stylist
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
    expect(req.request.params.has('staffId')).toBeFalse(); // "any stylist"
    expect(Array.from(el.querySelectorAll('.slot')).map((s) => s.textContent!.trim())).toEqual(['10:00 AM', '10:15 AM']);
    expect(continueBtn().disabled).toBeTrue();
    click('.slot');
    expect(continueBtn().disabled).toBeFalse();
  });

  it('sends the chosen stylist id when a specific stylist is selected', () => {
    clickText('.option-card', "Men's Haircut");
    click('.wizard-nav .btn--dark');
    clickText('.option-card', 'Test Stylist');
    click('.wizard-nav .btn--dark');
    const req = pickDayAndSlot();
    expect(req.request.params.get('staffId')).toBe('st1');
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
    toDateStep(); pickDayAndSlot(); click('.slot'); click('.wizard-nav .btn--dark');
    expect(el.querySelector('h2')!.textContent).toContain('Your details');
    click('button[type="submit"]');
    expect(el.querySelectorAll('.field__error').length).toBeGreaterThanOrEqual(3);
    http.expectNone((r) => r.method === 'POST');
  });

  it('books with identifiers and the chosen time only, then goes to the confirmation page', () => {
    toDateStep(); pickDayAndSlot(); click('.slot'); click('.wizard-nav .btn--dark');
    type('#b-name', 'Jane Doe'); type('#b-email', 'jane@example.com'); type('#b-phone', '(630) 555-0142');
    (el.querySelector('#b-sms') as HTMLInputElement).click();
    click('button[type="submit"]');
    const post = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/appointments'));
    expect(Object.keys(post.request.body).sort()).toEqual(['email', 'fullName', 'phone', 'serviceId', 'smsConsent', 'specialRequests', 'staffId', 'startsAt']);
    expect(post.request.body.serviceId).toBe('s1');
    expect(post.request.body.startsAt).toBe('2030-01-07T10:00:00-06:00');
    expect(post.request.body.smsConsent).toBeTrue();
    post.flush({ referenceNumber: 'KH-ABCDEFGH', status: 'PENDING', serviceName: "Men's Haircut", staffName: 'Test Stylist', startsAt: '2030-01-07T10:00:00-06:00', endsAt: '2030-01-07T10:30:00-06:00', durationMinutes: 30, estimatedPrice: null, customerName: 'Jane Doe', smsConsent: true, specialRequests: null }, { status: 201, statusText: 'Created' });
    expect(navigate).toHaveBeenCalled();
    expect((navigate.calls.mostRecent().args[0] as string[])[0]).toBe('/booking/confirmation');
  });

  it('returns to the time step with a clear message when the slot was just taken (409)', () => {
    toDateStep(); pickDayAndSlot(); click('.slot'); click('.wizard-nav .btn--dark');
    type('#b-name', 'Jane Doe'); type('#b-email', 'jane@example.com'); type('#b-phone', '6305550142');
    click('button[type="submit"]');
    http.expectOne((r) => r.method === 'POST').flush({ message: 'That time slot has just been taken. Please choose another.' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();
    http.expectOne(url('/appointments/availability')).flush(SLOTS); // times are refreshed automatically
    f.detectChanges();
    expect(el.querySelector('h2')!.textContent).toContain('Pick a date');
    expect(el.querySelector('.alert--error')!.textContent).toContain('just been taken');
    expect(navigate).not.toHaveBeenCalled();
  });
});
