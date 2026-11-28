import { Component, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';

import { PublicApi } from '../../core/services/public-api.service';
import { problemMessage } from '../../core/util/errors';
import { Alert } from '../../shared/components/alert';

/** Stand-in for Stripe's hosted page, used only when the backend runs with the MOCK payment gateway (local development / demos). */
@Component({
  selector: 'app-mock-pay',
  imports: [Alert],
  template: '<section class="section"><div class="container--narrow"><div class="confirm-card center"><span class="eyebrow">Test payment page</span><h1 style="font-size:2.2rem">Mock checkout</h1><p class="lead">This stands in for Stripe while no Stripe keys are configured. No real money moves.</p><p class="muted">Booking <strong>{{ ref() }}</strong></p><app-alert [message]="error()" /><p><button class="btn btn--primary" type="button" [disabled]="busy()" (click)="pay()">Simulate successful payment</button></p></div></div></section>',
})
export class MockPay {
  private readonly api = inject(PublicApi);
  private readonly router = inject(Router);

  readonly ref = input<string>('');
  readonly session = input<string>('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected pay(): void {
    this.busy.set(true);
    this.api.mockComplete(this.ref(), this.session()).subscribe({
      next: () => void this.router.navigate(['/booking/confirmation'], { queryParams: { ref: this.ref(), paid: 1 } }),
      error: (e: unknown) => { this.busy.set(false); this.error.set(problemMessage(e)); },
    });
  }
}
