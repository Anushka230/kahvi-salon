import { Component, computed, inject } from '@angular/core';

import { Category, ServiceItem } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';
import { loadable } from '../../core/util/loadable';
import { PageHero } from '../../shared/components/page-hero';
import { ServiceCard } from '../../shared/components/service-card';
import { forkJoin } from 'rxjs';

interface Group { category: Category; services: ServiceItem[]; }

@Component({
  selector: 'app-services',
  imports: [PageHero, ServiceCard],
  template: '<app-page-hero eyebrow="Our menu" title="Services" subtitle="Haircuts, color, treatments and styling. Prices and durations are set by the salon; where no price is listed, please contact us." />@if (state(); as s) {<section class="section"><div class="container">@if (s.status === \'loading\') { <div class="spinner" role="status" aria-label="Loading services"></div> }@if (s.status === \'error\') { <div class="alert alert--error" role="alert">{{ s.message }}</div> }@if (s.status === \'ready\') {@for (g of groups(s.data); track g.category.id) {<div class="category-block" [id]="g.category.name"><header><h2>{{ g.category.name }}</h2><span class="muted">{{ g.category.description }}</span></header><div class="grid grid--3">@for (svc of g.services; track svc.id) { <app-service-card [service]="svc" /> }</div></div>} @empty { <p class="empty">Services will be listed here soon.</p> }}</div></section>}',
})
export class Services {
  private readonly api = inject(PublicApi);
  protected readonly state = loadable(forkJoin({ categories: this.api.categories(), services: this.api.services() }));

  protected groups(data: { categories: Category[]; services: ServiceItem[] }): Group[] {
    return data.categories
      .map((category) => ({ category, services: data.services.filter((s) => s.categoryId === category.id) }))
      .filter((g) => g.services.length > 0);
  }
}
