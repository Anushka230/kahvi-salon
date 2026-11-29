import { Injectable, computed, inject, signal } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';
import { forkJoin } from 'rxjs';

import { BusinessHours, ContactSettings, Holiday, PublicSettings } from '../models/api.models';
import { PublicApi } from './public-api.service';

/** Shown until (or if) the API answers, so the site never renders blank contact details. Source: client brief. */
export const FALLBACK_CONTACT: ContactSettings = {
  name: 'Kahvi Hair Salon Inc.',
  address: '518 W Boughton Rd, Bolingbrook, Illinois, USA',
  phone: '+1 (630) 759-3950',
  email: '',
};

/** Shared, once-loaded salon facts (contact, hours, holidays, booking rules). */
@Injectable({ providedIn: 'root' })
export class SalonStore {
  private readonly api = inject(PublicApi);
  private readonly sanitizer = inject(DomSanitizer);
  private loaded = false;

  readonly settings = signal<PublicSettings | null>(null);
  readonly hours = signal<BusinessHours | null>(null);
  readonly holidays = signal<Holiday[]>([]);

  readonly contact = computed(() => this.settings()?.contact ?? FALLBACK_CONTACT);
  readonly phoneHref = computed(() => 'tel:' + this.contact().phone.replace(/[^+0-9]/g, ''));
  readonly mapsEmbedUrl = computed(
    () => 'https://www.google.com/maps?q=' + encodeURIComponent(this.contact().address) + '&output=embed',
  );
  /** Trusted because it is a fixed google.com prefix plus a URI-encoded address. */
  readonly mapEmbed = computed(() => this.sanitizer.bypassSecurityTrustResourceUrl(this.mapsEmbedUrl()));
  readonly mapsLinkUrl = computed(
    () => 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(this.contact().address),
  );

  load(): void {
    if (this.loaded) return;
    this.loaded = true;
    forkJoin({ s: this.api.settings(), h: this.api.businessHours(), hol: this.api.holidays() }).subscribe({
      next: ({ s, h, hol }) => { this.settings.set(s); this.hours.set(h); this.holidays.set(hol); },
      error: () => { this.loaded = false; },   // allow a retry on next use
    });
  }
}
