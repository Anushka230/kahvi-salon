import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { AppointmentView, CheckoutInfo } from '../models/api.models';
import { PublicApi } from './public-api.service';

interface RazorpaySuccess { razorpay_payment_id: string; razorpay_order_id: string; razorpay_signature: string; }
interface RazorpayCtor { new (options: Record<string, unknown>): { open(): void }; }

/**
 * Opens Razorpay's hosted checkout popup (same provider as the reference project). Card details go straight to Razorpay.
 * Only the public key id is sent to the browser; the server verifies the returned signature before marking anything paid.
 */
@Injectable({ providedIn: 'root' })
export class RazorpayLauncher {
  private readonly api = inject(PublicApi);
  private script: Promise<void> | null = null;

  /** Resolves with the paid appointment, or null if the customer closed the popup without paying. */
  async open(c: CheckoutInfo, reference: string, customer: { name: string; email: string; phone: string }): Promise<AppointmentView | null> {
    await this.load();
    const Razorpay = (window as unknown as { Razorpay?: RazorpayCtor }).Razorpay;
    if (!Razorpay || !c.keyId || !c.orderId) throw new Error('Online payment could not be started.');
    return new Promise<AppointmentView | null>((resolve, reject) => {
      const rzp = new Razorpay({
        key: c.keyId,
        order_id: c.orderId,
        amount: c.amount,
        currency: c.currency,
        name: 'Kahvi Beauty Salon',
        description: 'Appointment ' + reference,
        prefill: { name: customer.name, email: customer.email, contact: customer.phone },
        theme: { color: '#a58446' },
        handler: (r: RazorpaySuccess) => {
          firstValueFrom(this.api.razorpayVerify(reference, r.razorpay_order_id, r.razorpay_payment_id, r.razorpay_signature)).then(resolve, reject);
        },
        modal: { ondismiss: () => resolve(null) },
      });
      rzp.open();
    });
  }

  private load(): Promise<void> {
    if ((window as unknown as { Razorpay?: unknown }).Razorpay) return Promise.resolve();
    this.script ??= new Promise<void>((resolve, reject) => {
      const el = document.createElement('script');
      el.src = 'https://checkout.razorpay.com/v1/checkout.js';
      el.async = true;
      el.onload = () => resolve();
      el.onerror = () => { this.script = null; reject(new Error('Could not load the payment window. Check your connection.')); };
      document.head.appendChild(el);
    });
    return this.script;
  }
}
