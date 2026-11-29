import { Component, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';

import { PublicApi } from '../../core/services/public-api.service';
import { problemMessage } from '../../core/util/errors';
import { Alert } from '../../shared/components/alert';

/** Demo checkout, used while no real payment provider (Razorpay / Stripe) is connected. No real money moves and nothing is stored. */
@Component({
  selector: 'app-mock-pay',
  imports: [Alert],
  template: `
    <section class="section">
      <div class="container--narrow">
        <div class="confirm-card center">
          <span class="eyebrow">Demo payment</span>
          <h1 style="font-size:2.2rem">Secure checkout</h1>
          <p class="muted">Booking <strong>{{ ref() }}</strong>. This is a demo: use the sample card below, nothing is charged.</p>
          <div class="demo-pay">
            <label>Name on card<input value="Demo Customer" readonly></label>
            <label>Card number<input value="4242 4242 4242 4242" readonly></label>
            <div class="two"><label>Expiry<input value="12 / 34" readonly></label><label>CVC<input value="123" readonly></label></div>
          </div>
          <app-alert [message]="error()" />
          <p><button class="btn btn--primary" type="button" [disabled]="busy()" (click)="pay()">{{ busy() ? 'Processing...' : 'Pay now (demo)' }}</button></p>
        </div>
      </div>
    </section>`,
  styles: ['.demo-pay { text-align: left; max-width: 360px; margin: 1rem auto; display: grid; gap: .8rem; } .demo-pay label { display: grid; gap: .25rem; font-size: .85rem; color: var(--brown-soft); } .demo-pay input { background: #faf6f1; } .two { display: grid; grid-template-columns: 1fr 1fr; gap: .8rem; }'],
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
