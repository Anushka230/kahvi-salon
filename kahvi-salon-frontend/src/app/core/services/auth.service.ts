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
  readonly isCustomer = computed(() => this.isAuthenticated() && this.user()?.role === 'CUSTOMER');

  login(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(environment.apiUrl + '/auth/login', { email, password }).pipe(tap((res) => this.start(res)));
  }

  /** Public customer sign-up (CUSTOMER role: can never reach the merchant dashboard). Signs the customer in. */
  registerCustomer(fullName: string, email: string, phone: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(environment.apiUrl + '/auth/register-customer', { fullName, email, phone, password }).pipe(tap((res) => this.start(res)));
  }

  private start(res: AuthResponse): void {
    const s: Session = { token: res.token, expiresAt: res.expiresAt, user: res.user };
    this.session.set(s);
    try { sessionStorage.setItem(STORAGE_KEY, JSON.stringify(s)); } catch { /* storage unavailable */ }
  }

  logout(): void {
    this.session.set(null);
    try { sessionStorage.removeItem(STORAGE_KEY); } catch { /* ignore */ }
  }

  private isExpired(s: Session): boolean {
    return new Date(s.expiresAt).getTime() <= Date.now();
  }

  private restore(): Session | null {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const s = JSON.parse(raw) as Session;
      return s && s.token && !this.isExpired(s) ? s : null;
    } catch {
      return null;
    }
  }
}
