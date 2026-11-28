import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ServiceItem } from '../../core/models/api.models';
import { formatDuration } from '../../core/util/format';
import { Media } from './media';
import { Price } from './price';

@Component({
  selector: 'app-service-card',
  imports: [RouterLink, Price, Media],
  template: '<article class="service-card"><div class="service-card__media"><app-media [src]="service().imageUrl" [alt]="service().name" [label]="service().name" /></div><div class="service-card__body"><h3>{{ service().name }}</h3><p class="service-card__desc">{{ service().description }}</p><div class="service-card__meta"><span class="muted">{{ duration() }}</span><app-price [value]="service().price" /></div>@if (bookable()) { <a class="btn btn--outline btn--sm" routerLink="/book" [queryParams]="{ service: service().id }">Book this service</a> }</div></article>',
})
export class ServiceCard {
  readonly service = input.required<ServiceItem>();
  readonly bookable = input(true);
  protected duration(): string { return formatDuration(this.service().durationMinutes); }
}
