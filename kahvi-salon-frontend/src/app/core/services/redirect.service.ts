import { Injectable } from '@angular/core';

/** Full-page navigation (e.g. to Stripe's hosted checkout). Wrapped so tests can replace it. */
@Injectable({ providedIn: 'root' })
export class Redirector {
  to(url: string): void { window.location.assign(url); }
}
