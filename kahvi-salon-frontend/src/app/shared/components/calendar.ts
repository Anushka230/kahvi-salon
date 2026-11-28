import { Component, computed, input, output, signal } from '@angular/core';

import { isoWeekday, toIsoDate } from '../../core/util/format';

interface Cell { iso: string; day: number; disabled: boolean; }

/**
 * Accessible month calendar. It only greys out days that can never be booked (past, beyond the booking window,
 * closed weekdays, holidays). Actual availability is always fetched from the backend after a date is picked.
 */
@Component({
  selector: 'app-calendar',
  template: '<div class="calendar" role="group" aria-label="Choose a date"><div class="calendar__head"><button type="button" class="calendar__nav" aria-label="Previous month" [disabled]="!canPrev()" (click)="shift(-1)">&lsaquo;</button><strong aria-live="polite">{{ monthLabel() }}</strong><button type="button" class="calendar__nav" aria-label="Next month" [disabled]="!canNext()" (click)="shift(1)">&rsaquo;</button></div><div class="calendar__grid">@for (d of dows; track d) { <div class="calendar__dow" aria-hidden="true">{{ d }}</div> }@for (c of cells(); track $index) {@if (c) { <button type="button" class="calendar__day" [class.is-selected]="c.iso === selected()" [class.is-today]="c.iso === today()" [disabled]="c.disabled" [attr.aria-pressed]="c.iso === selected()" [attr.aria-label]="c.iso" [attr.data-date]="c.iso" (click)="picked.emit(c.iso)">{{ c.day }}</button> } @else { <span></span> }}</div></div>',
})
export class Calendar {
  readonly selected = input<string | null>(null);
  readonly today = input.required<string>();
  readonly minDate = input.required<string>();
  readonly maxDate = input.required<string>();
  readonly closedWeekdays = input<number[]>([]);
  readonly holidays = input<string[]>([]);
  readonly picked = output<string>();

  protected readonly dows = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  private readonly offset = signal(0);

  private readonly base = computed(() => {
    const [y, m] = (this.selected() ?? this.minDate()).split('-').map(Number);
    return { y, m0: m - 1 };
  });

  protected readonly cursor = computed(() => {
    const b = this.base();
    const idx = b.y * 12 + b.m0 + this.offset();
    return { y: Math.floor(idx / 12), m0: idx % 12 };
  });

  protected readonly monthLabel = computed(() => {
    const c = this.cursor();
    return new Intl.DateTimeFormat('en-US', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(Date.UTC(c.y, c.m0, 1)));
  });

  protected readonly cells = computed<(Cell | null)[]>(() => {
    const { y, m0 } = this.cursor();
    const days = new Date(Date.UTC(y, m0 + 1, 0)).getUTCDate();
    const out: (Cell | null)[] = Array.from({ length: isoWeekday(y, m0, 1) - 1 }, () => null);
    const closed = new Set(this.closedWeekdays());
    const hol = new Set(this.holidays());
    for (let d = 1; d <= days; d++) {
      const iso = toIsoDate(y, m0, d);
      const disabled = iso < this.minDate() || iso > this.maxDate() || closed.has(isoWeekday(y, m0, d)) || hol.has(iso);
      out.push({ iso, day: d, disabled });
    }
    return out;
  });

  protected canPrev(): boolean {
    const c = this.cursor();
    const [y, m] = this.minDate().split('-').map(Number);
    return c.y * 12 + c.m0 > y * 12 + (m - 1);
  }

  protected canNext(): boolean {
    const c = this.cursor();
    const [y, m] = this.maxDate().split('-').map(Number);
    return c.y * 12 + c.m0 < y * 12 + (m - 1);
  }

  protected shift(delta: number): void { this.offset.update((o) => o + delta); }
}
