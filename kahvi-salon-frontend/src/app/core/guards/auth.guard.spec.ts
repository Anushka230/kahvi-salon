import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, UrlTree, provideRouter } from '@angular/router';

import { AuthService } from '../services/auth.service';
import { adminGuard, loginPageGuard } from './auth.guard';

describe('admin route guards', () => {
  const isAdmin = signal(false);

  beforeEach(() => {
    isAdmin.set(false);
    TestBed.configureTestingModule({ providers: [provideRouter([]), { provide: AuthService, useValue: { isAdmin, isStaff: signal(false) } }] });
  });

  it('redirects signed-out visitors to /admin/login and remembers where they were going', () => {
    const result = TestBed.runInInjectionContext(() => adminGuard({} as never, { url: '/admin/staff' } as never));
    expect(result instanceof UrlTree).toBeTrue();
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/admin/login?returnUrl=%2Fadmin%2Fstaff');
  });

  it('lets a signed-in admin through', () => {
    isAdmin.set(true);
    expect(TestBed.runInInjectionContext(() => adminGuard({} as never, { url: '/admin/staff' } as never))).toBeTrue();
  });

  it('keeps signed-in admins off the login page, but shows it to everyone else', () => {
    expect(TestBed.runInInjectionContext(() => loginPageGuard({} as never, {} as never))).toBeTrue();
    isAdmin.set(true);
    const r = TestBed.runInInjectionContext(() => loginPageGuard({} as never, {} as never));
    expect(TestBed.inject(Router).serializeUrl(r as UrlTree)).toBe('/admin/dashboard');
  });
});
