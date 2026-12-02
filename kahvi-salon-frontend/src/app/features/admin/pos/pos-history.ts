import { Component, input } from '@angular/core';

import { PosRecords, PosTab } from './pos-records';

/** "Imported by POS" records (past appointments, customers, calls) for the existing Appointments / Customers pages. Open by default. */
@Component({
  selector: 'app-pos-history',
  imports: [PosRecords],
  template: `
    <details class="pos-history" open>
      <summary>{{ title() }}</summary>
      <p class="muted">Historical records imported from the salon's Excel files (2018 onward). They are read-only and kept separate from bookings made in this system.</p>
      <app-pos-records [filter]="{}" [tabs]="tabs()" [heading]="null" />
    </details>
  `,
})
export class PosHistory {
  readonly title = input.required<string>();
  readonly tabs = input.required<PosTab[]>();
}
