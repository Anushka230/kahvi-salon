import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Services } from './services';

const CATS = [
  { id: 'c1', name: 'Haircuts', description: null, sortOrder: 1 },
  { id: 'c2', name: 'Hair Coloring', description: null, sortOrder: 2 },
  { id: 'c3', name: 'Empty Category', description: null, sortOrder: 3 },
];
const svc = (id: string, name: string, categoryId: string, price: number | null, mins: number, image: string | null = null) =>
  ({ id, categoryId, categoryName: 'x', name, description: name + ' description', price, durationMinutes: mins, imageUrl: image, active: true, sortOrder: 1 });
const SERVICES = [svc('s1', "Women's Haircut", 'c1', null, 60), svc('s2', "Men's Haircut", 'c1', 30, 30), svc('s3', 'Full Hair Color', 'c2', null, 120, '/images/services/full-hair-color.jpg')];

describe('Services page (filter pills + card grid)', () => {
  function setup() {
    TestBed.configureTestingModule({ imports: [Services], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const f = TestBed.createComponent(Services);
    f.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne((r) => r.url.endsWith('/service-categories')).flush(CATS);
    http.expectOne((r) => r.url.endsWith('/services')).flush(SERVICES);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement };
  }
  const cards = (el: HTMLElement) => Array.from(el.querySelectorAll('.service-card h3')).map((h) => h.textContent!.trim());
  const pill = (el: HTMLElement, text: string) => Array.from(el.querySelectorAll('.tab')).find((t) => t.textContent!.trim() === text) as HTMLButtonElement;

  it('shows an "All" pill plus one pill per category that has services (and skips empty categories)', () => {
    const { el } = setup();
    expect(Array.from(el.querySelectorAll('.tab')).map((t) => t.textContent!.trim())).toEqual(['All', 'Haircuts', 'Hair Coloring']);
    expect(pill(el, 'All').classList).toContain('is-active');
  });

  it('shows every service in one grid by default', () => {
    const { el } = setup();
    expect(cards(el)).toEqual(["Women's Haircut", "Men's Haircut", 'Full Hair Color']);
  });

  it('filters the grid when a category pill is chosen, and back to everything with "All"', () => {
    const { f, el } = setup();
    pill(el, 'Hair Coloring').click(); f.detectChanges();
    expect(cards(el)).toEqual(['Full Hair Color']);
    expect(pill(el, 'Hair Coloring').getAttribute('aria-selected')).toBe('true');
    pill(el, 'Haircuts').click(); f.detectChanges();
    expect(cards(el)).toEqual(["Women's Haircut", "Men's Haircut"]);
    pill(el, 'All').click(); f.detectChanges();
    expect(cards(el).length).toBe(3);
  });

  it('puts the duration badge on the photo, the price beside the name, and a full-width Book button on every card', () => {
    const { el } = setup();
    const first = el.querySelector('.service-card')!;
    expect(first.querySelector('.service-card__media .service-card__badge')!.textContent).toContain('1 hr');
    expect(first.querySelector('.service-card__head h3')!.textContent).toContain("Women's Haircut");
    expect(first.querySelector('.service-card__head .price')!.textContent).toContain('Contact salon for pricing');   // never an invented price
    expect(el.querySelectorAll('.service-card__head .price')[1].textContent).toContain('$30.00');
    const book = first.querySelector('a.btn--block') as HTMLAnchorElement;
    expect(book.textContent).toContain('Book Appointment');
    expect(book.getAttribute('href')).toContain('/book?service=s1');
  });

  it('falls back to the default salon picture when a service has no photo', () => {
    const { el } = setup();
    const imgs = Array.from(el.querySelectorAll('.service-card__media img')).map((i) => i.getAttribute('src'));
    expect(imgs).toEqual(['/images/services/default.jpg', '/images/services/default.jpg', '/images/services/full-hair-color.jpg']);
  });

  it('drops to the default picture if a photo fails to load', () => {
    const { f, el } = setup();
    const img = el.querySelectorAll('.service-card__media img')[2] as HTMLImageElement;
    img.dispatchEvent(new Event('error')); f.detectChanges();
    expect((el.querySelectorAll('.service-card__media img')[2] as HTMLImageElement).getAttribute('src')).toBe('/images/services/default.jpg');
  });
});
