import { Component, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { AnOverview, StaffMember } from '../../../core/models/api.models';
import { AdminApi, StaffPayload } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { DAY_NAMES, formatClock, formatPrice, todayInSalon } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';
import { FieldError } from '../../../shared/components/field-error';
import { ImageUpload } from '../../../shared/components/image-upload';

const hhmm = (t: string | null | undefined): string => (t ? t.slice(0, 5) : '');

@Component({
  selector: 'app-admin-staff',
  imports: [ReactiveFormsModule, Alert, FieldError, ImageUpload],
  templateUrl: './admin-staff.html',
})
export class AdminStaff {
  private readonly api = inject(AdminApi);
  private readonly fb = inject(FormBuilder);

  protected readonly days = DAY_NAMES;
  protected readonly staff = signal<StaffMember[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly formError = signal<string | null>(null);
  protected readonly editing = signal<{ id: string | null } | null>(null);
  protected readonly saving = signal(false);

  protected readonly form = this.fb.group({
    fullName: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(150)]),
    specialization: this.fb.nonNullable.control(''),
    photoUrl: this.fb.control<string | null>(null),
    active: this.fb.nonNullable.control(true),
    week: this.fb.array(DAY_NAMES.map(() => this.weekRow(false, '10:00', '18:00'))),
    breaks: this.fb.array<ReturnType<AdminStaff['breakRow']>>([]),
  });

  /** All-time bookings and revenue per specialist, from the same analytics the dashboard uses (live bookings plus the POS import). */
  protected readonly stats = signal<AnOverview | null>(null);

  constructor() {
    this.load();
    this.api.analytics('2015-01-01', todayInSalon().iso).subscribe({ next: (o) => this.stats.set(o), error: () => undefined });
  }

  protected statFor(name: string): { bookings: number; completed: number; revenue: number } | null {
    const s = this.stats()?.staff.find((x) => x.name.trim().toLowerCase() === name.trim().toLowerCase());
    return s ? { bookings: s.bookings, completed: s.completed, revenue: s.revenue } : null;
  }
  protected money(v: number): string { return formatPrice(v); }

  private weekRow(enabled: boolean, start: string, end: string) {
    return this.fb.nonNullable.group({ enabled, start, end });
  }
  private breakRow(day = 1, start = '13:00', end = '14:00', label = '') {
    return this.fb.nonNullable.group({ day, start, end, label });
  }

  protected get week(): FormArray { return this.form.controls.week as FormArray; }
  protected get breaks(): FormArray { return this.form.controls.breaks as unknown as FormArray; }

  protected load(): void {
    this.loading.set(true);
    this.api.staff().subscribe({
      next: (s) => { this.staff.set(s); this.loading.set(false); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected openNew(): void { this.fill(null); this.editing.set({ id: null }); }
  protected edit(s: StaffMember): void { this.fill(s); this.editing.set({ id: s.id }); }

  private fill(s: StaffMember | null): void {
    this.formError.set(null);
    this.form.patchValue({ fullName: s?.fullName ?? '', specialization: s?.specialization ?? '', photoUrl: s?.photoUrl ?? null, active: s?.active ?? true });
    this.week.controls.forEach((row, i) => {
      const w = s?.availability.find((a) => a.dayOfWeek === i + 1);
      row.patchValue({ enabled: !!w, start: hhmm(w?.startTime) || '10:00', end: hhmm(w?.endTime) || '18:00' });
    });
    this.breaks.clear();
    (s?.breaks ?? []).forEach((b) => this.breaks.push(this.breakRow(b.dayOfWeek, hhmm(b.startTime), hhmm(b.endTime), b.label ?? '')));
  }

  protected addBreak(): void { this.breaks.push(this.breakRow()); }
  protected removeBreak(i: number): void { this.breaks.removeAt(i); }
  protected setPhoto(url: string | null): void { this.form.controls.photoUrl.setValue(url); }

  protected save(): void {
    const e = this.editing();
    if (!e) return;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const availability = (v.week as { enabled: boolean; start: string; end: string }[])
      .map((r, i) => ({ ...r, dayOfWeek: i + 1 }))
      .filter((r) => r.enabled);
    for (const r of availability) {
      if (!r.start || !r.end || r.start >= r.end) { this.formError.set(DAY_NAMES[r.dayOfWeek - 1] + ': start time must be before end time.'); return; }
    }
    const breaks = (v.breaks as { day: number; start: string; end: string; label: string }[]);
    for (const b of breaks) {
      if (!b.start || !b.end || b.start >= b.end) { this.formError.set('Each break needs a start time before its end time.'); return; }
    }
    const payload: StaffPayload = {
      fullName: v.fullName.trim(), specialization: v.specialization.trim() || null, photoUrl: v.photoUrl, active: v.active,
      availability: availability.map((r) => ({ dayOfWeek: r.dayOfWeek, startTime: r.start, endTime: r.end })),
      breaks: breaks.map((b) => ({ dayOfWeek: Number(b.day), startTime: b.start, endTime: b.end, label: b.label.trim() || null })),
    };
    this.saving.set(true);
    this.formError.set(null);
    (e.id ? this.api.updateStaff(e.id, payload) : this.api.createStaff(payload)).subscribe({
      next: () => { this.saving.set(false); this.editing.set(null); this.notice.set('Staff member saved.'); this.load(); },
      error: (err: unknown) => { this.saving.set(false); this.formError.set(problemMessage(err)); },
    });
  }

  protected toggleActive(s: StaffMember): void {
    const payload: StaffPayload = { fullName: s.fullName, specialization: s.specialization, photoUrl: s.photoUrl, active: !s.active, availability: s.availability, breaks: s.breaks };
    this.api.updateStaff(s.id, payload).subscribe({
      next: () => { this.notice.set(s.active ? 'Deactivated. They will no longer appear for booking.' : 'Activated.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected remove(s: StaffMember): void {
    if (!confirm('Delete ' + s.fullName + '? (Specialists with appointments must be deactivated instead.)')) return;
    this.api.deleteStaff(s.id).subscribe({
      next: () => { this.notice.set('Staff member deleted.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected summary(s: StaffMember): string {
    return s.availability.length
      ? s.availability.map((a) => DAY_NAMES[a.dayOfWeek - 1].slice(0, 3) + ' ' + formatClock(a.startTime) + '–' + formatClock(a.endTime)).join(', ')
      : 'No working hours set';
  }
}
