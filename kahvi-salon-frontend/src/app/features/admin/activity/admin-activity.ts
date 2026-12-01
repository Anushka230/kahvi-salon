import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AdminApi } from '../../../core/services/admin-api.service';
import { loadable } from '../../../core/util/loadable';
import { downloadCsv, shortDate } from '../../../core/util/export';
import { SALON_TZ } from '../../../core/util/format';

/** Activity and Excel import history. Alerts come from the existing notification feed; imports from the recorded import runs. */
@Component({
  selector: 'app-admin-activity',
  imports: [RouterLink],
  template: `
    <div class="row"><h1 style="margin:0">Activity &amp; imports</h1></div>
    <p class="muted">What happened recently, and every Excel file that was imported into the dashboard.</p>

    <section class="panel">
      <div class="dash-row"><h2>Excel import history</h2>
        @if (imports(); as i) { @if (i.status === 'ready' && i.data.length) { <button class="btn btn--dark btn--sm" type="button" (click)="exportImports()">Export CSV</button> } }
      </div>
      @switch (imports().status) {
        @case ('loading') { <div class="spinner" role="status" aria-label="Loading"></div> }
        @case ('error') { <p class="alert alert--error" role="alert">The import history could not be loaded.</p> }
        @default {
          @if (imports(); as i) { @if (i.status === 'ready') {
            <p class="muted">Each file is imported once; importing the same file again is refused. "Skipped" rows are duplicates, staff placeholders (lunch, break, closed days) or rows that could not be used. A run that failed is rolled back completely and leaves no record, so it does not appear here.</p>
            <div class="table-wrap"><table class="data">
              <thead><tr><th>Imported</th><th>File</th><th>Source</th><th class="num">Rows read</th><th class="num">Loaded</th><th class="num">Skipped</th><th>Result</th><th>Notes</th></tr></thead>
              <tbody>
                @for (b of i.data; track b.id) {
                  <tr><td>{{ day(b.importedAt) }}</td><td>{{ b.fileName }}</td><td>{{ b.source }}</td><td class="num">{{ b.rowsRead }}</td><td class="num">{{ b.rowsLoaded }}</td><td class="num">{{ b.rowsSkipped }}</td>
                      <td><span class="badge" [class.badge--COMPLETED]="b.rowsLoaded + b.rowsSkipped === b.rowsRead" [class.badge--PENDING]="b.rowsLoaded + b.rowsSkipped !== b.rowsRead">{{ b.rowsLoaded + b.rowsSkipped === b.rowsRead ? 'Success' : 'Check counts' }}</span></td>
                      <td>{{ b.notes || '-' }}</td></tr>
                } @empty { <tr><td colspan="8" class="center muted">No Excel files have been imported yet.</td></tr> }
              </tbody>
            </table></div>
          } }
        }
      }
    </section>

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
  protected readonly imports = loadable(this.api.posImports());
  protected readonly feed = loadable(this.api.notifications());

  protected day(iso: string): string { return shortDate(iso); }
  protected stamp(iso: string): string { return new Date(iso).toLocaleString('en-US', { timeZone: SALON_TZ, month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }); }

  protected exportImports(): void {
    const i = this.imports();
    if (i.status !== 'ready') return;
    downloadCsv('kahvi-excel-imports.csv', ['Imported', 'File', 'Source', 'Rows read', 'Loaded', 'Skipped', 'Notes'],
      i.data.map((b) => [b.importedAt, b.fileName, b.source, b.rowsRead, b.rowsLoaded, b.rowsSkipped, b.notes ?? '']));
  }
}
