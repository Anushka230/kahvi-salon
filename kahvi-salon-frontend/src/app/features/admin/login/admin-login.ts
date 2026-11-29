import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';

import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { problemMessage } from '../../../core/util/errors';
import { Alert } from '../../../shared/components/alert';
import { FieldError } from '../../../shared/components/field-error';

@Component({
  selector: 'app-admin-login',
  imports: [ReactiveFormsModule, Alert, FieldError],
  template: '<main class="admin-login"><div class="card"><div class="brand" style="align-items:center;margin-bottom:1.5rem"><span class="brand__name">KAHVI</span><span class="brand__sub">Merchant portal</span></div>@if (expired) { <app-alert kind="info" message="Your session expired. Please sign in again." /> }<app-alert [message]="error()" /><form [formGroup]="form" (ngSubmit)="submit()" novalidate><div class="field"><label for="a-email">Email</label><input id="a-email" type="email" formControlName="email" autocomplete="username" [class.invalid]="form.controls.email.invalid && form.controls.email.touched"><app-field-error [control]="form.controls.email" /></div><div class="field"><label for="a-pass">Password</label><input id="a-pass" type="password" formControlName="password" autocomplete="current-password" [class.invalid]="form.controls.password.invalid && form.controls.password.touched"><app-field-error [control]="form.controls.password" /></div><button class="btn btn--dark" style="width:100%" type="submit" [disabled]="loading()">@if (loading()) { <span class="spinner spinner--inline"></span> } Sign in</button></form><p class="center muted mt-1" style="font-size:.85rem">@if (siteUrl) { <a [href]="siteUrl">&larr; Back to website</a> }</p></div></main>',
})
export class AdminLogin {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly siteUrl = environment.customerUrl;
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly expired = this.route.snapshot.queryParamMap.has('expired');

  protected readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]],
  });

  protected submit(): void {
    this.error.set(null);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const { email, password } = this.form.getRawValue();
    this.loading.set(true);
    this.auth.login(email.trim(), password).subscribe({
      next: () => {
        this.loading.set(false);
        if (this.auth.isStaff()) { void this.router.navigateByUrl('/staff'); return; }
        if (!this.auth.isAdmin()) {
          this.auth.logout();
          this.error.set('This account does not have access to the merchant portal. Customers sign in on the website.');
          return;
        }
        const ret = this.route.snapshot.queryParamMap.get('returnUrl');
        // only allow in-app admin paths as a return target (no open redirect)
        void this.router.navigateByUrl(ret && ret.startsWith('/admin') && !ret.startsWith('//') ? ret : '/admin/dashboard');
      },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e, 'Could not sign in.')); },
    });
  }
}
