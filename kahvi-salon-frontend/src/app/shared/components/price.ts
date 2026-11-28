import { Component, computed, input } from '@angular/core';

import { PRICE_UNAVAILABLE, formatPrice } from '../../core/util/format';

/** Renders a price, or the literal "Contact salon for pricing" when none is set (never an invented number). */
@Component({
  selector: 'app-price',
  template: '<span [class]="cls()">{{ text() }}</span>',
})
export class Price {
  readonly value = input<number | null | undefined>(null);
  protected readonly text = computed(() => formatPrice(this.value()));
  protected readonly cls = computed(() => (this.text() === PRICE_UNAVAILABLE ? 'price price--none' : 'price'));
}
