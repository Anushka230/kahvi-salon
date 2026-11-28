import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { Header } from './header';

describe('Header (navigation)', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [Header], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
  });

  it('links to every public page and the booking page', () => {
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    const hrefs = Array.from((f.nativeElement as HTMLElement).querySelectorAll('nav a')).map((a) => a.getAttribute('href'));
    expect(hrefs).toEqual(['/', '/about', '/services', '/gallery', '/contact', '/book']);
  });

  it('toggles the mobile menu and exposes its state to assistive tech', () => {
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const toggle = el.querySelector('.nav-toggle') as HTMLButtonElement;
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    toggle.click(); f.detectChanges();
    expect(el.querySelector('nav')!.classList).toContain('is-open');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    (el.querySelector('nav a') as HTMLAnchorElement).click(); f.detectChanges();
    expect(el.querySelector('nav')!.classList).not.toContain('is-open');
  });
});
