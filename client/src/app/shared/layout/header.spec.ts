import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { AuthService } from '../../core/services/auth.service';
import { Header } from './header';

describe('Header (navigation)', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [Header], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
  });

  it('links to every public page and the booking page', () => {
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    const hrefs = Array.from((f.nativeElement as HTMLElement).querySelectorAll('nav a')).map((a) => a.getAttribute('href'));
    expect(hrefs).toEqual(['/', '/about', '/services', '/team', '/contact', '/login', '/book']);   // Login sits next to Book Appointment
  });

  it('shows My Account and Log out (instead of Login) for a signed-in customer', () => {
    const auth = TestBed.inject(AuthService);
    (auth as unknown as { session: { set(v: unknown): void } }).session.set({ token: 't', expiresAt: new Date(Date.now() + 3600_000).toISOString(), user: { id: '1', email: 'c@x.com', fullName: 'C', role: 'CUSTOMER' } });
    const f = TestBed.createComponent(Header);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(Array.from(el.querySelectorAll('nav a')).map((a) => a.getAttribute('href'))).toContain('/account');
    expect(Array.from(el.querySelectorAll('nav a')).map((a) => a.getAttribute('href'))).not.toContain('/login');
    expect(el.textContent).toContain('Log out');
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
