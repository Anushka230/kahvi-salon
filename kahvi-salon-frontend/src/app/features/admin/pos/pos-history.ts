import { Component, input, signal } from '@angular/core';

import { PosRecords, PosTab } from './pos-records';

/** Collapsible "imported salon history" section for the existing Appointments / Customers pages. Loads only when opened. */
@Component({
  selector: 'app-pos-history',
  imports: [PosRecords],
  template: `
    <details class="pos-history" (toggle)="opened.set($any($event.target).open)">
      <summary>{{ title() }}</summary>
      @if (opened()) {
        <p class="muted">Past salon records imported from your POS (2018 onward). They are read-only and kept separate from online bookings.</p>
        <app-pos-records [filter]="{}" [tabs]="[tab()]" [heading]="null" />
      }
    </details>
  `,
})
export class PosHistory {
  readonly title = input.required<string>();
  readonly tab = input.required<PosTab>();
  protected readonly opened = signal(false);
}
