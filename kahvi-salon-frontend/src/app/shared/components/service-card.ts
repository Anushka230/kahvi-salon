import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ServiceItem } from '../../core/models/api.models';
import { formatDuration } from '../../core/util/format';
import { Media } from './media';
import { Price } from './price';

/** The salon-interior picture shown when a service has no photo of its own. */
export const DEFAULT_SERVICE_IMAGE = '/images/services/default.jpg';

@Component({
  selector: 'app-service-card',
  imports: [RouterLink, Price, Media],
  template: '<article class="service-card"><div class="service-card__media"><app-media [src]="service().imageUrl" [fallback]="defaultImage" [alt]="service().name" [label]="service().name" /><span class="service-card__badge">{{ duration() }}</span></div><div class="service-card__body"><div class="service-card__head" [class.service-card__head--stack]="service().price === null"><h3>{{ service().name }}</h3><app-price [value]="service().price" /></div><p class="service-card__desc">{{ service().description }}</p>@if (bookable()) { <a class="btn btn--primary btn--block" routerLink="/book" [queryParams]="{ service: service().id }">Book Appointment</a> }</div></article>',
})
export class ServiceCard {
  readonly service = input.required<ServiceItem>();
  readonly bookable = input(true);
  protected readonly defaultImage = DEFAULT_SERVICE_IMAGE;
  protected duration(): string { return formatDuration(this.service().durationMinutes); }
}
