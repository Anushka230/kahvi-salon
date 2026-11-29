import { Component, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';

import { Category, ServiceItem } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';
import { loadable } from '../../core/util/loadable';
import { PageHero } from '../../shared/components/page-hero';
import { ServiceCard } from '../../shared/components/service-card';

@Component({
  selector: 'app-services',
  imports: [PageHero, ServiceCard],
  templateUrl: './services.html',
})
export class Services {
  private readonly api = inject(PublicApi);
  protected readonly state = loadable(forkJoin({ categories: this.api.categories(), services: this.api.services() }));

  /** 'ALL' or a category id. */
  protected readonly selected = signal<string>('ALL');

  /** Only categories that actually have active services get a filter pill. */
  protected pills(data: { categories: Category[]; services: ServiceItem[] }): Category[] {
    return data.categories.filter((c) => data.services.some((s) => s.categoryId === c.id));
  }

  protected visible(data: { services: ServiceItem[] }): ServiceItem[] {
    const sel = this.selected();
    return sel === 'ALL' ? data.services : data.services.filter((s) => s.categoryId === sel);
  }

  protected count(data: { services: ServiceItem[] }, categoryId: string): number {
    return data.services.filter((s) => s.categoryId === categoryId).length;
  }
}
