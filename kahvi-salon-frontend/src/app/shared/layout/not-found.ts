import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-not-found',
  imports: [RouterLink],
  template: '<section class="section center"><div class="container--narrow"><span class="eyebrow">404</span><h1>Page not found</h1><p class="lead">The page you are looking for does not exist.</p><a class="btn btn--primary" routerLink="/">Back to home</a></div></section>',
})
export class NotFound {}
