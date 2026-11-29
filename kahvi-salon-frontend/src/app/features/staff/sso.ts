import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../../core/services/auth.service';

/** Landing page for admin/staff who signed in on the customer site's sign-in page: takes over the session, then moves on. */
@Component({
  selector: 'app-sso',
  template: '<main class="admin-login"><div class="card center"><p>Signing you in&hellip;</p></div></main>',
})
export class Sso {
  constructor() {
    const auth = inject(AuthService);
    const router = inject(Router);
    const fragment = window.location.hash.replace(/^#s=/, '');
    history.replaceState(null, '', window.location.pathname);   // never leave the token in the address bar / history
    if (fragment && auth.adopt(fragment)) void router.navigateByUrl(auth.isStaff() ? '/staff' : '/admin/dashboard', { replaceUrl: true });
    else void router.navigateByUrl('/admin/login', { replaceUrl: true });
  }
}
