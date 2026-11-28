import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Calendar } from './calendar';

@Component({
  imports: [Calendar],
  template: '<app-calendar [today]="today" [minDate]="today" [maxDate]="max" [closedWeekdays]="closed()" [holidays]="holidays()" [selected]="selected()" (picked)="picked = $event" />',
})
class Host {
  today = '2026-12-07'; // Monday
  max = '2027-01-20';
  closed = signal<number[]>([3, 7]);
  holidays = signal<string[]>(['2026-12-25']);
  selected = signal<string | null>(null);
  picked: string | null = null;
}

describe('Calendar (date selection)', () => {
  let fixture: ComponentFixture<Host>;
  const day = (iso: string) => fixture.nativeElement.querySelector('[data-date="' + iso + '"]') as HTMLButtonElement;

  beforeEach(() => {
    fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
  });

  it('disables past dates, closed weekdays, holidays and dates beyond the booking window', () => {
    expect(day('2026-12-07').disabled).toBeFalse(); // today, open Monday
    expect(day('2026-12-06').disabled).toBeTrue();  // yesterday
    expect(day('2026-12-09').disabled).toBeTrue();  // Wednesday (closed weekday)
    expect(day('2026-12-13').disabled).toBeTrue();  // Sunday (closed weekday)
    expect(day('2026-12-10').disabled).toBeFalse(); // Thursday
  });

  it('disables holidays and anything past the advance limit', () => {
    fixture.componentInstance.selected.set('2026-12-25');
    fixture.detectChanges();
    expect(day('2026-12-25').disabled).toBeTrue();
    // jump forward to January to check the max date
    const next = fixture.nativeElement.querySelector('[aria-label="Next month"]') as HTMLButtonElement;
    next.click(); fixture.detectChanges();
    expect(day('2027-01-19').disabled).toBeFalse(); // Tuesday inside the window (the 20th is a closed Wednesday)
    expect(day('2027-01-21').disabled).toBeTrue(); // one day past the advance limit
  });

  it('emits the chosen date when an enabled day is clicked and ignores disabled days', () => {
    day('2026-12-10').click();
    expect(fixture.componentInstance.picked).toBe('2026-12-10');
    fixture.componentInstance.picked = null;
    day('2026-12-09').click(); // disabled buttons do not fire click
    expect(fixture.componentInstance.picked).toBeNull();
  });

  it('cannot navigate to months before today', () => {
    const prev = fixture.nativeElement.querySelector('[aria-label="Previous month"]') as HTMLButtonElement;
    expect(prev.disabled).toBeTrue();
  });

  it('marks the selected date for assistive tech', () => {
    fixture.componentInstance.selected.set('2026-12-10');
    fixture.detectChanges();
    expect(day('2026-12-10').getAttribute('aria-pressed')).toBe('true');
  });
});
