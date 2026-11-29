import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { PublicApi } from '../../core/services/public-api.service';
import { SalonStore } from '../../core/services/salon-store.service';
import { problemMessage } from '../../core/util/errors';
import { phoneValidator } from '../../core/util/validators';
import { Alert } from '../../shared/components/alert';
import { FieldError } from '../../shared/components/field-error';
import { HoursList } from '../../shared/components/hours-list';
import { PageHero } from '../../shared/components/page-hero';

@Component({
  selector: 'app-contact',
  imports: [ReactiveFormsModule, RouterLink, PageHero, HoursList, Alert, FieldError],
  templateUrl: './contact.html',
})
export class Contact {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(PublicApi);
  protected readonly store = inject(SalonStore);

  protected readonly sending = signal(false);
  protected readonly sent = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    phone: ['', [phoneValidator]],
    message: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(2000)]],
  });

  protected submit(): void {
    this.error.set(null);
    this.sent.set(false);
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.sending.set(true);
    const v = this.form.getRawValue();
    this.api.sendContact({ name: v.name, email: v.email, phone: v.phone || null, message: v.message }).subscribe({
      next: () => { this.sending.set(false); this.sent.set(true); this.form.reset(); },
      error: (e: unknown) => { this.sending.set(false); this.error.set(problemMessage(e)); },
    });
  }
}
