import { Component, computed, inject, input } from '@angular/core';

import { BusinessHoursDay } from '../../core/models/api.models';
import { SalonStore } from '../../core/services/salon-store.service';
import { DAY_NAMES, formatClock, isoWeekday, todayInSalon } from '../../core/util/format';

/** Opening hours. Shows a provisional notice until the owner marks the hours as verified in the admin dashboard. */
@Component({
  selector: 'app-hours-list',
  template: '<ul class="hours-list">@for (d of days(); track d.dayOfWeek) { <li [class.today]="d.dayOfWeek === today"><span>{{ name(d) }}</span><span>{{ label(d) }}</span></li> } @empty { <li>Loading hours…</li> }</ul>@if (showNotice() && !verified()) { <p class="hours-note" style="font-size:.8rem;margin-top:.8rem">Hours are provisional. Please call to confirm before visiting.</p> }',
})
export class HoursList {
  private readonly store = inject(SalonStore);
  readonly showNotice = input(true);
  protected readonly today = (() => { const t = todayInSalon(); return isoWeekday(t.y, t.m0, t.d); })();
  protected readonly days = computed<BusinessHoursDay[]>(() => this.store.hours()?.hours ?? []);
  protected readonly verified = computed(() => this.store.hours()?.verified ?? false);
  protected name(d: BusinessHoursDay): string { return DAY_NAMES[d.dayOfWeek - 1]; }
  protected label(d: BusinessHoursDay): string { return d.closed ? 'Closed' : formatClock(d.openTime) + ' – ' + formatClock(d.closeTime); }
}
