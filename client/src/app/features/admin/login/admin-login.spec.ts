import { withInterceptors } from '@angular/common/http';
import { authInterceptor } from '../../../core/interceptors/auth.interceptor';
import { errorInterceptor } from '../../../core/interceptors/error.interceptor';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { AdminLogin } from './admin-login';

describe('AdminLogin', () => {
  function setup() {
    sessionStorage.clear();
    TestBed.configureTestingModule({ imports: [AdminLogin], providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])), provideHttpClientTesting()] });
    const f = TestBed.createComponent(AdminLogin);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, http: TestBed.inject(HttpTestingController), router: TestBed.inject(Router) };
  }
  const type = (el: HTMLElement, sel: string, v: string) => { const i = el.querySelector(sel) as HTMLInputElement; i.value = v; i.dispatchEvent(new Event('input')); };

  it('requires both fields', () => {
    const { f, el, http } = setup();
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    f.detectChanges();
    expect(el.querySelectorAll('.field__error').length).toBe(2);
    http.expectNone(() => true);
  });

  it('shows a friendly error for bad credentials and stays on the page', () => {
    const { f, el, http } = setup();
    type(el, '#a-email', 'owner@kahvi.test'); type(el, '#a-pass', 'wrong');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    http.expectOne((r) => r.url.endsWith('/auth/login')).flush({ message: 'Invalid email or password' }, { status: 401, statusText: 'Unauthorized' });
    f.detectChanges();
    expect(el.querySelector('.alert--error')?.textContent).toContain('Invalid email or password');
  });

  it('stores the session and navigates to the dashboard on success', () => {
    const { el, http, router } = setup();
    const nav = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    type(el, '#a-email', 'owner@kahvi.test'); type(el, '#a-pass', 'correct-password');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    http.expectOne((r) => r.url.endsWith('/auth/login')).flush({
      token: 't', expiresAt: new Date(Date.now() + 3600_000).toISOString(), user: { id: '1', email: 'owner@kahvi.test', fullName: 'Owner', role: 'ADMIN' },
    });
    expect(nav).toHaveBeenCalledWith('/admin/dashboard');
    expect(sessionStorage.getItem('kahvi.admin.session')).toContain('owner@kahvi.test');
  });
});
