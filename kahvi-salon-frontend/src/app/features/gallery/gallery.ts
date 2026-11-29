import { Component, computed, inject, signal } from '@angular/core';

import { GalleryCategory, GalleryPhoto } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';
import { loadable } from '../../core/util/loadable';
import { PageHero } from '../../shared/components/page-hero';

const CATEGORY_LABELS: Record<GalleryCategory, string> = {
  HAIRCUTS: 'Haircuts',
  HAIR_COLORING: 'Hair Coloring',
  HIGHLIGHTS: 'Highlights',
  BALAYAGE: 'Balayage',
  HAIR_TRANSFORMATIONS: 'Hair Transformations',
  STYLING: 'Styling',
  FACIALS: 'Facials',
  NAILS: 'Nails',
  MAKEUP: 'Makeup',
  MASSAGE: 'Massage',
  THREADING_WAXING: 'Threading & Waxing',
};

@Component({
  selector: 'app-gallery',
  imports: [PageHero],
  templateUrl: './gallery.html',
})
export class Gallery {
  private readonly api = inject(PublicApi);
  protected readonly state = loadable(this.api.gallery());
  protected readonly categories = Object.entries(CATEGORY_LABELS).map(([value, label]) => ({ value: value as GalleryCategory, label }));
  protected readonly selected = signal<GalleryCategory | 'ALL'>('ALL');
  protected readonly lightbox = signal<GalleryPhoto | null>(null);
  protected readonly placeholders = [0, 1, 2, 3, 4, 5];

  protected filtered(photos: GalleryPhoto[]): GalleryPhoto[] {
    const sel = this.selected();
    return sel === 'ALL' ? photos : photos.filter((p) => p.category === sel);
  }

  /** Bundled sample photos live under /images/; the notice disappears once the owner replaces them. */
  protected hasSamples(photos: GalleryPhoto[]): boolean { return photos.some((p) => p.imageUrl.startsWith('/images/')); }

  protected label(c: GalleryCategory): string { return CATEGORY_LABELS[c]; }
}
