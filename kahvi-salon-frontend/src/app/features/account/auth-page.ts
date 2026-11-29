import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { environment } from '../../../environments/environment';
import { AuthService } from '../../core/services/auth.service';
import { Redirector } from '../../core/services/redirect.service';
import { SalonStore } from '../../core/services/salon-store.service';
import { DemoAccount } from '../../core/models/api.models';
import { problemMessage } from '../../core/util/errors';
import { phoneValidator } from '../../core/util/validators';
import { Alert } from '../../shared/components/alert';
import { FieldError } from '../../shared/components/field-error';
import { GoogleButton } from '../../shared/components/google-button';

/**
 * Customer login / sign-up (JWT). Sign in with email or mobile number + password, or "Continue with Google"
 * (the backend verifies Google's ID token, then issues the same JWT). Salon staff use the merchant portal instead.
 */
@Component({
  selector: 'app-auth-page',
  imports: [ReactiveFormsModule, RouterLink, Alert, FieldError, GoogleButton],
  template: `
    <section class="auth-bg">
      <div class="auth-card">
        <div class="auth-logo" aria-hidden="true">K</div>
        <h1>{{ register ? 'Join Our Community' : 'Welcome Back' }}</h1>
        <p class="muted center" style="margin:.4rem 0 1.4rem">
          @if (register) { Already a member? <a routerLink="/login" [queryParams]="retQuery">Sign in</a> }
          @else { Or <a routerLink="/register" [queryParams]="retQuery">Start your journey with us</a> }
        </p>
        @if (booking) { <p class="alert alert--info" role="status">Please sign in or create an account to book your appointment. It only takes a moment, and you will come straight back to booking.</p> }

        <app-alert [message]="error()" />
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          @if (register) {
            <div class="field">
              <label for="r-name">Full name</label>
              <input id="r-name" type="text" formControlName="fullName" autocomplete="name" [class.invalid]="form.controls.fullName.invalid && form.controls.fullName.touched">
              <app-field-error [control]="form.controls.fullName" />
            </div>
            <div class="field">
              <label for="r-phone">Mobile number</label>
              <input id="r-phone" type="tel" formControlName="phone" autocomplete="tel" [class.invalid]="form.controls.phone.invalid && form.controls.phone.touched">
              <app-field-error [control]="form.controls.phone" />
            </div>
            <div class="field">
              <label for="r-email">Email</label>
              <input id="r-email" type="email" formControlName="email" autocomplete="email" [class.invalid]="form.controls.email.invalid && form.controls.email.touched">
              <app-field-error [control]="form.controls.email" />
            </div>
          } @else {
            <div class="field">
              <label for="r-email">Email or Phone Number</label>
              <input id="r-email" type="text" formControlName="identifier" autocomplete="username" [class.invalid]="form.controls.identifier.invalid && form.controls.identifier.touched">
              <app-field-error [control]="form.controls.identifier" />
            </div>
          }
          <div class="field">
            <label for="r-pass">Password</label>
            <input id="r-pass" type="password" formControlName="password" [autocomplete]="register ? 'new-password' : 'current-password'" [class.invalid]="form.controls.password.invalid && form.controls.password.touched">
            <app-field-error [control]="form.controls.password" />
          </div>
          @if (!register) {
            <div class="auth-row">
              <label class="auth-check"><input type="checkbox" formControlName="remember"> Remember me</label>
              <button type="button" class="auth-link" (click)="forgot.set(!forgot())">Forgot password?</button>
            </div>
            @if (forgot()) {
              <p class="alert alert--info" role="status">Password reset by email isn't set up yet. Please call the salon on <a [href]="store.phoneHref()">{{ store.contact().phone }}</a> and we will help, or use Continue with Google.</p>
            }
          }
          <button class="btn btn--primary" style="width:100%;margin-top:.6rem" type="submit" [disabled]="loading()">
            @if (loading()) { <span class="spinner spinner--inline"></span> } {{ register ? 'Create account' : 'Sign in' }}
          </button>
        </form>

        <div class="auth-divider"><span>or continue with</span></div>
        <app-google-button (credential)="google($event)" />

        @if (!register && demoCards().length) {
          <p class="muted center" style="margin:1.4rem 0 .6rem;font-size:.8rem">Demo Credentials</p>
          <div class="demo-grid">
            @for (a of demoCards(); track a.email) {
              <button type="button" class="demo-card" (click)="fill(a)">
                <strong>{{ a.label }}</strong><span>{{ a.email }}</span><span>{{ a.password }}</span>
              </button>
            }
          </div>
        }
      </div>
    </section>
  `,
  styles: [`
    .auth-bg { min-height: calc(100vh - var(--header-h)); display: grid; place-items: center; padding: 2.5rem 1rem; background: linear-gradient(rgba(58,40,29,.55), rgba(58,40,29,.55)), url('/images/hero.jpg') center / cover; }
    .auth-card { width: 100%; max-width: 460px; background: rgba(255,255,255,.94); backdrop-filter: blur(10px); border-radius: 18px; padding: 2.2rem 2.2rem 2rem; box-shadow: 0 25px 60px rgba(0,0,0,.3); }
    .auth-logo { width: 52px; height: 52px; margin: 0 auto 1rem; border-radius: 50%; display: grid; place-items: center; background: linear-gradient(135deg, var(--champagne), var(--champagne-dark)); color: #fff; font-family: var(--serif); font-size: 1.6rem; box-shadow: 0 0 0 4px rgba(201,166,107,.25); }
    h1 { text-align: center; font-size: 2.1rem; margin: 0; }
    .auth-row { display: flex; justify-content: space-between; align-items: center; margin: .2rem 0 .6rem; font-size: .92rem; }
    .auth-check { display: inline-flex; gap: .5rem; align-items: center; cursor: pointer; }
    .auth-link { background: none; border: 0; padding: 0; font: inherit; color: var(--champagne-dark); cursor: pointer; }
    .demo-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(120px, 1fr)); gap: .6rem; }
    .demo-card { text-align: left; background: var(--cream); border: 0; border-radius: 10px; padding: .6rem .7rem; cursor: pointer; font: inherit; display: flex; flex-direction: column; gap: 2px; }
    .demo-card:hover { background: var(--beige); }
    .demo-card strong { color: var(--champagne-dark); }
    .demo-card span { font-size: .72rem; color: var(--brown-soft); word-break: break-all; }
    .auth-divider { display: flex; align-items: center; gap: .8rem; margin: 1.4rem 0 1rem; color: var(--brown-soft); font-size: .85rem; }
    .auth-divider::before, .auth-divider::after { content: ''; flex: 1; height: 1px; background: var(--line); }
  `],
})
export class AuthPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  protected readonly store = inject(SalonStore);
  private readonly redirect = inject(Redirector);

  protected readonly register = this.route.snapshot.data['mode'] === 'register';
  private readonly returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
  /** Sent here by the Book Appointment button: keep the target through sign-in / sign-up. */
  protected readonly booking = !!this.returnUrl && this.returnUrl.startsWith('/book');
  protected readonly retQuery = this.returnUrl ? { returnUrl: this.returnUrl } : {};
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly forgot = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    fullName: ['', this.register ? [Validators.required, Validators.maxLength(150)] : []],
    phone: ['', this.register ? [Validators.required, phoneValidator] : []],
    email: ['', this.register ? [Validators.required, Validators.email] : []],
    identifier: ['', this.register ? [] : [Validators.required]],
    password: ['', this.register ? [Validators.required, Validators.minLength(8), Validators.maxLength(72)] : [Validators.required]],
    remember: [false],
  });

  constructor() { this.store.load(); }

  protected google(credential: string): void {
    this.error.set(null);
    this.loading.set(true);
    this.auth.loginWithGoogle(credential).subscribe({
      next: () => { this.loading.set(false); this.done(); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e, 'Google sign-in failed. Please try again or use your email.')); },
    });
  }

  private done(): void {
    const ret = this.route.snapshot.queryParamMap.get('returnUrl');
    void this.router.navigateByUrl(ret && ret.startsWith('/') && !ret.startsWith('//') ? ret : '/account');
  }

  /** Admin / staff sign in here too (like the reference): continue on the merchant portal with the same login. */
  private toMerchantPortal(): void {
    const fragment = this.auth.handoffFragment();
    const base = environment.merchantUrl;
    this.auth.logout();   // the customer site keeps no staff session
    if (!fragment || !base) { this.error.set('Salon staff sign in on the merchant portal.'); return; }
    this.redirect.to(base + '/sso#s=' + fragment);
  }

  /** Admin and staff only: customers just sign up. */
  protected demoCards(): DemoAccount[] { return (this.store.settings()?.demoAccounts ?? []).filter((a) => a.role !== 'CUSTOMER'); }

  protected fill(a: DemoAccount): void {
    this.form.patchValue({ identifier: a.email, password: a.password });
    this.error.set(null);
  }

  protected submit(): void {
    this.error.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    this.loading.set(true);
    const call = this.register
      ? this.auth.registerCustomer(v.fullName.trim(), v.email.trim(), v.phone.trim(), v.password)
      : this.auth.login(v.identifier.trim(), v.password, v.remember);
    call.subscribe({
      next: () => {
        this.loading.set(false);
        if (!this.auth.isCustomer()) { this.toMerchantPortal(); return; }
        this.done();
      },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e, this.register ? 'Could not create your account.' : 'Could not sign in. Check your details and try again.')); },
    });
  }
}
