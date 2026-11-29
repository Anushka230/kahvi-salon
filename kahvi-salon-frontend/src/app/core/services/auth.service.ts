import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthResponse, AuthUser } from '../models/api.models';

const STORAGE_KEY = 'kahvi.admin.session';

interface Session { token: string; expiresAt: string; user: AuthUser; }

/**
 * Holds the admin session. The token lives in sessionStorage (cleared when the tab closes). This is a deliberate
 * trade-off for a pure-SPA/REST design; the backend re-checks the user and role on every request regardless.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly session = signal<Session | null>(this.restore());

  readonly user = computed(() => this.session()?.user ?? null);
  readonly token = computed(() => {
    const s = this.session();
    return s && !this.isExpired(s) ? s.token : null;
  });
  readonly isAuthenticated = computed(() => this.token() !== null);
  readonly isAdmin = computed(() => this.isAuthenticated() && this.user()?.role === 'ADMIN');
  readonly isStaff = computed(() => this.isAuthenticated() && this.user()?.role === 'STAFF');
  readonly isCustomer = computed(() => this.isAuthenticated() && this.user()?.role === 'CUSTOMER');

  /** identifier = email, or (customers) mobile number. remember = keep the login after the browser is closed. */
  login(identifier: string, password: string, remember = false): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(environment.apiUrl + '/auth/login', { email: identifier, password }).pipe(tap((res) => this.start(res, remember)));
  }

  /** Public customer sign-up (CUSTOMER role: can never reach the merchant dashboard). Signs the customer in. */
  registerCustomer(fullName: string, email: string, phone: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(environment.apiUrl + '/auth/register-customer', { fullName, email, phone, password }).pipe(tap((res) => this.start(res)));
  }

  /** Hands the current session to the other portal (admin/staff sign in on the customer-site page, then continue on the merchant portal). */
  handoffFragment(): string | null {
    const s = this.session();
    return s ? btoa(unescape(encodeURIComponent(JSON.stringify(s)))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '') : null;
  }

  /** Accepts a session handed over by the customer site (validated: shape, role and expiry). */
  adopt(fragment: string): boolean {
    try {
      const b64 = fragment.replace(/-/g, '+').replace(/_/g, '/');
      const s = JSON.parse(decodeURIComponent(escape(atob(b64)))) as Session;
      if (!s?.token || !s.user?.role || !['ADMIN', 'STAFF'].includes(s.user.role) || this.isExpired(s)) return false;
      this.start({ token: s.token, expiresAt: s.expiresAt, user: s.user }, false);
      return true;
    } catch { return false; }
  }

  /** Customer sign-in with a Google ID token (verified by the backend). */
  loginWithGoogle(credential: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(environment.apiUrl + '/auth/google', { credential }).pipe(tap((res) => this.start(res)));
  }

  /** Keeps the signed-in customer's cached profile current (e.g. after adding a phone number). */
  updateUser(user: AuthUser): void {
    const s = this.session();
    if (!s) return;
    const next = { ...s, user };
    this.session.set(next);
    try { (localStorage.getItem(STORAGE_KEY) ? localStorage : sessionStorage).setItem(STORAGE_KEY, JSON.stringify(next)); } catch { /* ignore */ }
  }

  private start(res: AuthResponse, remember = false): void {
    const s: Session = { token: res.token, expiresAt: res.expiresAt, user: res.user };
    this.session.set(s);
    try {
      (remember ? localStorage : sessionStorage).setItem(STORAGE_KEY, JSON.stringify(s));
      (remember ? sessionStorage : localStorage).removeItem(STORAGE_KEY);
    } catch { /* storage unavailable */ }
  }

  logout(): void {
    this.session.set(null);
    try { sessionStorage.removeItem(STORAGE_KEY); localStorage.removeItem(STORAGE_KEY); } catch { /* ignore */ }
  }

  private isExpired(s: Session): boolean {
    return new Date(s.expiresAt).getTime() <= Date.now();
  }

  private restore(): Session | null {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY) ?? localStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const s = JSON.parse(raw) as Session;
      return s && s.token && !this.isExpired(s) ? s : null;
    } catch {
      return null;
    }
  }
}
