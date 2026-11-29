import { Component, input } from '@angular/core';

@Component({
  selector: 'app-page-hero',
  template: '<section class="page-hero"><div class="container"><span class="eyebrow">{{ eyebrow() }}</span><h1>{{ title() }}</h1>@if (subtitle()) { <p>{{ subtitle() }}</p> }</div></section>',
})
export class PageHero {
  readonly eyebrow = input('Kahvi Beauty Salon');
  readonly title = input.required<string>();
  readonly subtitle = input('');
}
