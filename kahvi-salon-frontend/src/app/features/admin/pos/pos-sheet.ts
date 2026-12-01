import { Component, computed, inject, signal } from '@angular/core';

import { PosFilter } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { loadable } from '../../../core/util/loadable';
import { PosRecords } from './pos-records';

/** Dashboard section: the POS service sheets (stylist / hour / customer) with every column, filterable by year and stylist. */
@Component({
  selector: 'app-pos-sheet',
  imports: [PosRecords],
  template: `
    <section class="panel">
      <div class="dash-row">
        <h2>Stylist sheet <span class="muted">(imported by POS)</span></h2>
        <div class="dash-nav">
          <label class="muted" for="sheet-year">Year</label>
          <select id="sheet-year" (change)="year.set($any($event.target).value)">
            <option value="">All years</option>
            @for (y of years(); track y) { <option [value]="y">{{ y }}</option> }
          </select>
          <label class="muted" for="sheet-stylist">Stylist</label>
          <select id="sheet-stylist" (change)="stylist.set($any($event.target).value)">
            <option value="">All stylists</option>
            @if (meta(); as m) { @if (m.status === 'ready') { @for (s of m.data.stylists; track s.id) { <option [value]="s.id">{{ s.name }}</option> } } }
          </select>
        </div>
      </div>
      <app-pos-records [filter]="filter()" [tabs]="['lines']" [heading]="null" />
    </section>
  `,
})
export class PosSheet {
  protected readonly meta = loadable(inject(AdminApi).posMeta());
  protected readonly year = signal('');
  protected readonly stylist = signal('');

  protected readonly years = computed(() => {
    const m = this.meta();
    const out: number[] = [];
    if (m.status === 'ready') {
      const lo = Number((m.data.firstAppointmentDate ?? '').slice(0, 4)) || new Date().getFullYear();
      const hi = Math.max(Number((m.data.lastAppointmentDate ?? '').slice(0, 4)) || lo, new Date().getFullYear());
      for (let y = hi; y >= Math.min(lo, 2015); y--) out.push(y);
    }
    return out;
  });

  protected readonly filter = computed<PosFilter>(() => {
    const f: PosFilter = {};
    const y = this.year();
    if (y) { f.from = y + '-01-01'; f.to = y + '-12-31'; }
    if (this.stylist()) f.stylistId = Number(this.stylist());
    return f;
  });
}
