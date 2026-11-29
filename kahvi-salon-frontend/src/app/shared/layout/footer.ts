import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { environment } from '../../../environments/environment';
import { SalonStore } from '../../core/services/salon-store.service';
import { HoursList } from '../components/hours-list';

@Component({
  selector: 'app-footer',
  imports: [RouterLink, HoursList],
  template: '<footer class="site-footer"><div class="container"><div class="site-footer__grid"><div><div class="brand"><span class="brand__name" style="color:#fff">KAHVI</span><span class="brand__sub">Beauty Salon</span></div><p style="margin-top:1.2rem;max-width:30ch">Your beauty, your style, your confidence.</p></div><div><h4>Explore</h4><ul class="footer-list"><li><a routerLink="/about">About Us</a></li><li><a routerLink="/services">Services</a></li><li><a routerLink="/gallery">Gallery</a></li><li><a routerLink="/contact">Contact</a></li><li><a routerLink="/book">Book Appointment</a></li><li><a routerLink="/appointment/lookup">Find my appointment</a></li></ul></div><div><h4>Visit</h4><address style="font-style:normal"><p>{{ store.contact().name }}<br>{{ store.contact().address }}</p><p><a [href]="store.phoneHref()">{{ store.contact().phone }}</a></p><p><a [href]="store.mapsLinkUrl()" target="_blank" rel="noopener">Get directions</a></p></address></div><div><h4>Hours</h4><app-hours-list /></div></div><div class="site-footer__bottom"><span>&copy; {{ year }} {{ store.contact().name }}. All rights reserved.</span>@if (merchantLogin) { <a [href]="merchantLogin" rel="noopener">Staff sign in</a> }</div></div></footer>',
})
export class Footer {
  protected readonly store = inject(SalonStore);
  protected readonly year = new Date().getFullYear();
  /** The merchant portal is a separate site; the customer site only links to it. */
  protected readonly merchantLogin = environment.merchantUrl ? environment.merchantUrl + '/admin/login' : '';
}
