import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { PublicApi } from '../../core/services/public-api.service';
import { loadable } from '../../core/util/loadable';
import { Media } from '../../shared/components/media';
import { PageHero } from '../../shared/components/page-hero';

/** Our Team: shows the specialists the owner has added in the merchant portal (names, roles and photos are never made up). */
@Component({
  selector: 'app-team',
  imports: [RouterLink, PageHero, Media],
  template: `
    <app-page-hero eyebrow="Meet the people" title="Our Team" subtitle="The specialists who will take care of you at Kahvi Beauty Salon." />
    <section class="section">
      <div class="container">
        @if (staff(); as s) {
          @if (s.status === 'loading') { <div class="spinner" role="status" aria-label="Loading team"></div> }
          @if (s.status === 'error') { <div class="alert alert--error" role="alert">{{ s.message }}</div> }
          @if (s.status === 'ready') {
            @if (s.data.length) {
              <div class="grid grid--3">
                @for (m of s.data; track m.id) {
                  <article class="team-card">
                    <div class="team-card__photo"><app-media [src]="m.photoUrl" [alt]="m.fullName" [label]="m.fullName" /></div>
                    <h3>{{ m.fullName }}</h3>
                    @if (m.specialization) { <p class="team-card__role">{{ m.specialization }}</p> }
                    <a class="btn btn--outline btn--sm" routerLink="/book" [queryParams]="{ staff: m.id }">Book with {{ first(m.fullName) }}</a>
                  </article>
                }
              </div>
            } @else {
              <p class="lead center">Our team will be introduced here soon.</p>
            }
          }
        }
        <p class="center mt-3"><a class="btn btn--primary" routerLink="/book">Book Appointment</a></p>
      </div>
    </section>
  `,
})
export class Team {
  protected readonly staff = loadable(inject(PublicApi).staff());
  protected first(name: string): string { return name.trim().split(' ')[0]; }
}
