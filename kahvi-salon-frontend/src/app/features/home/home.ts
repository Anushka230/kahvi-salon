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
  protected readonly staff = loadable(this.api.staff());

  // Real counts from the database (never made-up marketing numbers).
  protected readonly stats = computed(() => {
    const sv = this.services();
    const st = this.staff();
    const out: { value: string; label: string }[] = [];
    if (sv.status === 'ready' && sv.data.length) {
      out.push({ value: String(sv.data.length), label: 'Services to choose from' });
      out.push({ value: String(new Set(sv.data.map((x) => x.categoryName)).size), label: 'Beauty categories' });
    }
    if (st.status === 'ready' && st.data.length) out.push({ value: String(st.data.length), label: st.data.length === 1 ? 'Specialist' : 'Specialists' });
    out.push({ value: '24/7', label: 'Online booking' });
    return out;
  });

  protected stars(n: number): string { return '★'.repeat(n) + '☆'.repeat(5 - n); }

  protected readonly features = [
    { icon: '✨', title: 'Personalized Consultations', text: 'We listen first, then recommend a look that suits you, your routine and your style.' },
    { icon: '💆', title: 'Dedicated Specialists', text: 'Our team is dedicated to crafting your perfect look, from facials and hair to nails, massage and makeup.' },
    { icon: '⏳', title: 'Easy Online Booking', text: 'Choose your service and specialist, pick a time that works, and get a confirmation by text.' },
  ];

  // Clearly marked placeholders: replace with verified customer reviews (with permission) before launch.
  protected readonly reviewPlaceholders = [1, 2, 3];

  protected readonly previewTiles = computed(() => {
    const s = this.gallery();
    const photos = s.status === 'ready' ? s.data.slice(0, 5) : [];
    return Array.from({ length: 5 }, (_, i) => photos[i] ?? null);
  });
}
