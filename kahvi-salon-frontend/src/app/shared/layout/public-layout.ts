import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { SalonStore } from '../../core/services/salon-store.service';
import { ChatWidget } from '../components/chat-widget';
import { Footer } from './footer';
import { Header } from './header';

@Component({
  selector: 'app-public-layout',
  imports: [RouterOutlet, Header, Footer, ChatWidget],
  template: '<a class="skip-link" href="#main">Skip to content</a><app-header /><main id="main" tabindex="-1"><router-outlet /></main><app-footer /><app-chat-widget />',
})
export class PublicLayout {
  constructor() { inject(SalonStore).load(); }
}
