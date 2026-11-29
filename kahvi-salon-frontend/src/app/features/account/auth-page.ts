import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/services/auth.service';
import { problemMessage } from '../../core/util/errors';
import { phoneValidator } from '../../core/util/validators';
import { Alert } from '../../shared/components/alert';
import { FieldError } from '../../shared/components/field-error';
import { GoogleButton } from '../../shared/components/google-button';
import { PageHero } from '../../shared/components/page-hero';

/** Customer login / sign-up. Customer accounts can only see their own bookings; they never reach the merchant portal. */
@Component({
  selector: 'app-auth-page',
  imports: [ReactiveFormsModule, RouterLink, PageHero, Alert, FieldError, GoogleButton],
  template: `
    <app-page-hero [eyebrow]="register ? 'Join our community' : 'Welcome back'" [title]="register ? 'Create your account' : 'Log in'"
      [subtitle]="register ? 'Join our community for faster booking and all your appointments in one place.' : 'Log in to see your appointments and book faster.'" />
    <section class="section">
      <div class="container" style="max-width:480px">
        <div class="card" style="padding:2rem">
          <app-alert [message]="error()" />
          <app-google-button (credential)="google($event)" />
          <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
            @if (register) {
              <div class="field">
                <label for="r-name">Full name <span class="req" aria-hidden="true">*</span></label>
                <input id="r-name" type="text" formControlName="fullName" autocomplete="name" [class.invalid]="form.controls.fullName.invalid && form.controls.fullName.touched">
                <app-field-error [control]="form.controls.fullName" />
              </div>
              <div class="field">
                <label for="r-phone">Mobile number <span class="req" aria-hidden="true">*</span></label>
                <input id="r-phone" type="tel" formControlName="phone" autocomplete="tel" [class.invalid]="form.controls.phone.invalid && form.controls.phone.touched">
                <app-field-error [control]="form.controls.phone" />
              </div>
            }
            <div class="field">
              <label for="r-email">Email <span class="req" aria-hidden="true">*</span></label>
              <input id="r-email" type="email" formControlName="email" autocomplete="email" [class.invalid]="form.controls.email.invalid && form.controls.email.touched">
              <app-field-error [control]="form.controls.email" />
            </div>
            <div class="field">
              <label for="r-pass">Password <span class="req" aria-hidden="true">*</span></label>
              <input id="r-pass" type="password" formControlName="password" [autocomplete]="register ? 'new-password' : 'current-password'" [class.invalid]="form.controls.password.invalid && form.controls.password.touched">
              <app-field-error [control]="form.controls.password" />
            </div>
            <button class="btn btn--primary" style="width:100%" type="submit" [disabled]="loading()">
              @if (loading()) { <span class="spinner spinner--inline"></span> } {{ register ? 'Join now' : 'Log in' }}
            </button>
          </form>
          <p class="center muted mt-1">
            @if (register) { Already a member? <a routerLink="/login">Log in</a> } @else { New here? <a routerLink="/register">Join our community</a> }
          </p>
        </div>
      </div>
    </section>
  `,
})
export class AuthPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly register = this.route.snapshot.data['mode'] === 'register';
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    fullName: ['', this.register ? [Validators.required, Validators.maxLength(150)] : []],
    phone: ['', this.register ? [Validators.required, phoneValidator] : []],
    email: ['', [Validators.required, Validators.email]],
    password: ['', this.register ? [Validators.required, Validators.minLength(8), Validators.maxLength(72)] : [Validators.required]],
  });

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

  protected submit(): void {
    this.error.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    this.loading.set(true);
    const call = this.register
      ? this.auth.registerCustomer(v.fullName.trim(), v.email.trim(), v.phone.trim(), v.password)
      : this.auth.login(v.email.trim(), v.password);
    call.subscribe({
      next: () => {
        this.loading.set(false);
        if (!this.auth.isCustomer()) {   // owners sign in on the merchant portal, not here
          this.auth.logout();
          this.error.set('Salon staff sign in on the merchant portal.');
          return;
        }
        this.done();
      },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e, this.register ? 'Could not create your account.' : 'Could not log in.')); },
    });
  }
}
