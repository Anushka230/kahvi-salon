import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { PublicApi } from '../../core/services/public-api.service';
import { SalonStore } from '../../core/services/salon-store.service';
import { loadable } from '../../core/util/loadable';
import { HoursList } from '../../shared/components/hours-list';
import { Media } from '../../shared/components/media';
import { ServiceCard } from '../../shared/components/service-card';

@Component({
  selector: 'app-home',
  imports: [RouterLink, HoursList, ServiceCard, Media],
  templateUrl: './home.html',
})
export class Home {
  private readonly api = inject(PublicApi);
  protected readonly store = inject(SalonStore);
  protected readonly services = loadable(this.api.services());
  protected readonly gallery = loadable(this.api.gallery());
  protected readonly reviews = loadable(this.api.reviews());

  protected stars(n: number): string { return '★'.repeat(n) + '☆'.repeat(5 - n); }

  protected readonly features = [
    { icon: '01', title: 'Personalized consultations', text: 'We listen first, then recommend a look that suits your hair, your routine and your style.' },
    { icon: '02', title: 'A calm, welcoming space', text: 'A relaxed salon environment where you can unwind while you are cared for.' },
    { icon: '03', title: 'Services for every need', text: 'From everyday haircuts to color, treatments and special occasion styling, all in one place.' },
    { icon: '04', title: 'Booking made simple', text: 'Choose your service and stylist, pick a time that works, and get a confirmation by text.' },
  ];

  // Clearly marked placeholders: replace with verified customer reviews (with permission) before launch.
  protected readonly reviewPlaceholders = [1, 2, 3];

  protected readonly previewTiles = computed(() => {
    const s = this.gallery();
    const photos = s.status === 'ready' ? s.data.slice(0, 5) : [];
    return Array.from({ length: 5 }, (_, i) => photos[i] ?? null);
  });
}
