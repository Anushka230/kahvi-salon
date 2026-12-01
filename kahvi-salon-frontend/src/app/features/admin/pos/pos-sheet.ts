import { Component, computed, inject, input, signal } from '@angular/core';

import { PosFilter } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { loadable } from '../../../core/util/loadable';
import { PosRecords } from './pos-records';

/** Dashboard section: the POS service sheets (stylist / hour / customer) with every column, filterable by year and stylist. */
@Component({
  selector: 'app-pos-sheet',
  imports: [PosRecords],
  template: `
    <div class="dash-nav tbl-bar">
      <span class="badge badge--pos">Imported by POS</span>
      <label class="muted" for="sheet-stylist">Stylist</label>
      <select id="sheet-stylist" (change)="stylist.set($any($event.target).value)">
        <option value="">All stylists</option>
        @if (meta(); as m) { @if (m.status === 'ready') { @for (s of m.data.stylists; track s.id) { <option [value]="s.id">{{ s.name }}</option> } } }
      </select>
      <span class="muted">Follows the dashboard date range ({{ from() }} to {{ to() }}).</span>
    </div>
    <app-pos-records [filter]="filter()" [tabs]="['lines']" [heading]="null" />
  `,
})
export class PosSheet {
  protected readonly meta = loadable(inject(AdminApi).posMeta());
  readonly from = input.required<string>();
  readonly to = input.required<string>();
  protected readonly stylist = signal('');

  protected readonly filter = computed<PosFilter>(() => {
    const f: PosFilter = { from: this.from(), to: this.to() };
    if (this.stylist()) f.stylistId = Number(this.stylist());
    return f;
  });
}
