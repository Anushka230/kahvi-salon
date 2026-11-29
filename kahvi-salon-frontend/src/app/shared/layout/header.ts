import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';

import { AuthService } from '../../core/services/auth.service';
import { SalonStore } from '../../core/services/salon-store.service';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive],
  template: `<header class="site-header"><div class="container site-header__inner">
    <a class="brand" routerLink="/" aria-label="Kahvi Beauty Salon home"><span class="brand__name">KAHVI</span><span class="brand__sub">Beauty Salon</span></a>
    <button class="nav-toggle" type="button" aria-label="Toggle menu" [attr.aria-expanded]="open()" aria-controls="primary-nav" (click)="open.set(!open())"><span></span><span></span><span></span></button>
    <nav id="primary-nav" class="nav" [class.is-open]="open()" aria-label="Primary" (click)="open.set(false)">
      <a class="nav__link" routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">Home</a>
      <a class="nav__link" routerLink="/about" routerLinkActive="active">About</a>
      <a class="nav__link" routerLink="/services" routerLinkActive="active">Services</a>
      <a class="nav__link" routerLink="/team" routerLinkActive="active">Our Team</a>
      <a class="nav__link" routerLink="/contact" routerLinkActive="active">Contact</a>
      @if (auth.isCustomer()) {
        <a class="nav__link" routerLink="/account" routerLinkActive="active">My Account</a>
        <button class="nav__link nav__btn" type="button" (click)="logout()">Log out</button>
      } @else {
        <a class="nav__link" routerLink="/login" routerLinkActive="active">Login</a>
      }
      <a class="btn btn--primary btn--sm" routerLink="/book">Book Appointment</a>
    </nav></div></header>`,
})
export class Header {
  protected readonly open = signal(false);
  protected readonly store = inject(SalonStore);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected logout(): void { this.auth.logout(); void this.router.navigateByUrl('/'); }
}
