import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../../core/services/admin-api.service';
import { loadable } from '../../../core/util/loadable';
import { SALON_TZ } from '../../../core/util/format';

/** Activity and Excel import history. Alerts come from the existing notification feed; imports from the recorded import runs. */
@Component({
  selector: 'app-admin-activity',
  imports: [RouterLink],
  template: `
    <div class="row"><h1 style="margin:0">Activity</h1></div>
    <p class="muted">What happened recently in the salon.</p>

    <p><a class="btn btn--outline btn--sm" routerLink="/admin/import">Excel Data Import &amp; history</a></p>

    <section class="panel">
      <div class="dash-row"><h2>Recent activity</h2><a class="btn btn--outline btn--sm" routerLink="/admin/appointments">Appointments</a></div>
      @switch (feed().status) {
        @case ('loading') { <div class="spinner" role="status" aria-label="Loading"></div> }
        @case ('error') { <p class="alert alert--error" role="alert">Activity could not be loaded.</p> }
        @default {
          @if (feed(); as f) { @if (f.status === 'ready') {
            <div class="table-wrap"><table class="data">
              <thead><tr><th>When</th><th>Type</th><th>Activity</th><th>Reference</th></tr></thead>
              <tbody>
                @for (n of f.data.items; track n.id) { <tr><td>{{ stamp(n.createdAt) }}</td><td><span class="badge">{{ n.type.replace('_', ' ') }}</span></td><td>{{ n.message }}</td><td>{{ n.referenceNumber || '-' }}</td></tr> }
                @empty { <tr><td colspan="4" class="center muted">Nothing yet. New bookings, cancellations and payments appear here.</td></tr> }
              </tbody>
            </table></div>
          } }
        }
      }
    </section>
  `,
})
export class AdminActivity {
  private readonly api = inject(AdminApi);
  protected readonly feed = loadable(this.api.notifications());

  protected stamp(iso: string): string { return new Date(iso).toLocaleString('en-US', { timeZone: SALON_TZ, month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }); }

}
