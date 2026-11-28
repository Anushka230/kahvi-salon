import { withInterceptors } from '@angular/common/http';
import { authInterceptor } from '../../core/interceptors/auth.interceptor';
import { errorInterceptor } from '../../core/interceptors/error.interceptor';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { Contact } from './contact';

describe('Contact form (validation)', () => {
  function setup() {
    TestBed.configureTestingModule({ imports: [Contact], providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])), provideHttpClientTesting()] });
    const f = TestBed.createComponent(Contact);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement, http: TestBed.inject(HttpTestingController) };
  }
  const type = (el: HTMLElement, sel: string, v: string) => {
    const i = el.querySelector(sel) as HTMLInputElement;
    i.value = v;
    i.dispatchEvent(new Event('input'));
  };

  it('blocks submission and shows errors for empty and malformed input', () => {
    const { f, el, http } = setup();
    type(el, '#c-email', 'nope');
    type(el, '#c-phone', '123');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    f.detectChanges();
    const errors = Array.from(el.querySelectorAll('.field__error')).map((e) => e.textContent);
    expect(errors.some((t) => t!.includes('required'))).toBeTrue();
    expect(errors.some((t) => t!.includes('valid email'))).toBeTrue();
    expect(errors.some((t) => t!.includes('valid mobile'))).toBeTrue();
    http.expectNone(() => true); // nothing was sent
  });

  it('sends a valid message and confirms to the visitor', () => {
    const { f, el, http } = setup();
    type(el, '#c-name', 'Jane Doe');
    type(el, '#c-email', 'jane@example.com');
    type(el, '#c-message', 'Do you offer bridal styling?');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const req = http.expectOne((r) => r.url.endsWith('/contact'));
    expect(req.request.body.email).toBe('jane@example.com');
    req.flush(null, { status: 202, statusText: 'Accepted' });
    f.detectChanges();
    expect(el.querySelector('.alert--success')?.textContent).toContain('Thank you');
  });

  it('shows the API error when sending fails', () => {
    const { f, el, http } = setup();
    type(el, '#c-name', 'Jane'); type(el, '#c-email', 'j@example.com'); type(el, '#c-message', 'Hello there, friends');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    http.expectOne((r) => r.url.endsWith('/contact')).flush({ message: 'x' }, { status: 500, statusText: 'err' });
    f.detectChanges();
    expect(el.querySelector('.alert--error')?.textContent).toContain('server had a problem');
  });
});
