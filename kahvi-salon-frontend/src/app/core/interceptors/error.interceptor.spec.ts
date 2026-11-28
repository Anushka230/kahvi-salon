import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';

import { environment } from '../../../environments/environment';
import { ApiProblem } from '../models/api.models';
import { AuthService } from '../services/auth.service';
import { authInterceptor } from './auth.interceptor';
import { errorInterceptor } from './error.interceptor';

describe('HTTP interceptors (API error handling)', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  const token = signal<string | null>(null);
  const logout = jasmine.createSpy('logout');
  const navigate = jasmine.createSpy('navigate').and.resolveTo(true);
  const API = environment.apiUrl;

  beforeEach(() => {
    token.set(null);
    logout.calls.reset();
    navigate.calls.reset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { token, logout } },
        { provide: Router, useValue: { navigate } },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  function failWith(status: number, body: object): ApiProblem {
    let problem!: ApiProblem;
    http.get(API + '/x').subscribe({ error: (e: ApiProblem) => (problem = e) });
    ctrl.expectOne(API + '/x').flush(body, { status, statusText: 'err' });
    return problem;
  }

  it('adds the bearer token to API calls only', () => {
    token.set('abc');
    http.get(API + '/admin/x').subscribe();
    expect(ctrl.expectOne(API + '/admin/x').request.headers.get('Authorization')).toBe('Bearer abc');
    http.get('https://maps.example.com/x').subscribe();
    expect(ctrl.expectOne('https://maps.example.com/x').request.headers.has('Authorization')).toBeFalse();
  });

  it('surfaces the server message and field errors for 4xx responses', () => {
    const p = failWith(400, { message: 'Validation failed', fieldErrors: { email: 'Enter a valid email address.' } });
    expect(p.status).toBe(400);
    expect(p.message).toBe('Validation failed');
    expect(p.fieldErrors?.['email']).toContain('valid email');
  });

  it('hides server internals behind a friendly message for 5xx responses', () => {
    const p = failWith(500, { message: 'NullPointerException at com.kahvi...' });
    expect(p.message).not.toContain('NullPointer');
    expect(p.message).toContain('server had a problem');
  });

  it('reports a network failure as a connection problem', () => {
    let problem!: ApiProblem;
    http.get(API + '/x').subscribe({ error: (e: ApiProblem) => (problem = e) });
    ctrl.expectOne(API + '/x').error(new ProgressEvent('error'), { status: 0 });
    expect(problem.message).toContain('Cannot reach the server');
  });

  it('explains rate limiting', () => {
    expect(failWith(429, {}).message).toContain('Too many requests');
  });

  it('logs the admin out and returns to the login page when a signed-in request gets a 401', () => {
    token.set('expired-or-revoked');
    failWith(401, { message: 'Authentication required' });
    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/admin/login'], { queryParams: { expired: 1 } });
  });

  it('does not log out or redirect when the login attempt itself is rejected', () => {
    token.set(null);
    let problem!: ApiProblem;
    http.post(API + '/auth/login', {}).subscribe({ error: (e: ApiProblem) => (problem = e) });
    ctrl.expectOne(API + '/auth/login').flush({ message: 'Invalid email or password' }, { status: 401, statusText: 'x' });
    expect(logout).not.toHaveBeenCalled();
    expect(problem.message).toBe('Invalid email or password');
  });
});
