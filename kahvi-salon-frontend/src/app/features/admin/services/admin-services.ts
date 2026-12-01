import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin } from 'rxjs';

import { AnOverview, Category, ServiceItem } from '../../../core/models/api.models';
import { AdminApi, ServicePayload } from '../../../core/services/admin-api.service';
import { fieldErrors, problemMessage } from '../../../core/util/errors';
import { formatDuration, formatPrice, todayInSalon } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';
import { FieldError } from '../../../shared/components/field-error';
import { ImageUpload } from '../../../shared/components/image-upload';
import { Media } from '../../../shared/components/media';

@Component({
  selector: 'app-admin-services',
  imports: [ReactiveFormsModule, Alert, FieldError, ImageUpload, Media],
  templateUrl: './admin-services.html',
})
export class AdminServices {
  private readonly api = inject(AdminApi);
  private readonly fb = inject(FormBuilder);

  protected readonly services = signal<ServiceItem[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly editing = signal<{ id: string | null } | null>(null);
  protected readonly saving = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly editingCategory = signal<string | null>(null);

  protected readonly form = this.fb.group({
    categoryId: this.fb.nonNullable.control('', Validators.required),
    name: this.fb.nonNullable.control('', [Validators.required, Validators.maxLength(150)]),
    description: this.fb.nonNullable.control('', Validators.maxLength(1000)),
    price: this.fb.control<number | null>(null, [Validators.min(0)]),
    durationMinutes: this.fb.nonNullable.control(60, [Validators.required, Validators.min(5), Validators.max(720)]),
    imageUrl: this.fb.control<string | null>(null),
    active: this.fb.nonNullable.control(true),
    sortOrder: this.fb.nonNullable.control(0, Validators.min(0)),
  });

  protected readonly catForm = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    description: [''],
    sortOrder: [0],
  });

  /** All-time bookings and revenue per service (live bookings plus the POS import), from the dashboard analytics. */
  protected readonly stats = signal<AnOverview | null>(null);

  constructor() {
    this.load();
    this.api.analytics('2015-01-01', todayInSalon().iso).subscribe({ next: (o) => this.stats.set(o), error: () => undefined });
  }

  protected statFor(name: string): { bookings: number; revenue: number } | null {
    const s = this.stats()?.services.find((x) => x.name.trim().toLowerCase() === name.trim().toLowerCase());
    return s ? { bookings: s.bookings, revenue: s.revenue } : null;
  }

  protected load(): void {
    this.loading.set(true);
    forkJoin({ s: this.api.services(), c: this.api.categories() }).subscribe({
      next: ({ s, c }) => { this.services.set(s); this.categories.set(c); this.loading.set(false); },
      error: (e: unknown) => { this.loading.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected openNew(): void {
    this.formError.set(null);
    this.form.reset({ categoryId: this.categories()[0]?.id ?? '', name: '', description: '', price: null, durationMinutes: 60, imageUrl: null, active: true, sortOrder: 0 });
    this.editing.set({ id: null });
  }

  protected edit(s: ServiceItem): void {
    this.formError.set(null);
    this.form.reset({ categoryId: s.categoryId, name: s.name, description: s.description ?? '', price: s.price, durationMinutes: s.durationMinutes, imageUrl: s.imageUrl, active: s.active, sortOrder: s.sortOrder });
    this.editing.set({ id: s.id });
  }

  protected save(): void {
    const e = this.editing();
    if (!e) return;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const payload: ServicePayload = {
      categoryId: v.categoryId, name: v.name.trim(), description: v.description.trim() || null, price: v.price,
      durationMinutes: v.durationMinutes, imageUrl: v.imageUrl, active: v.active, sortOrder: v.sortOrder,
    };
    this.saving.set(true);
    this.formError.set(null);
    (e.id ? this.api.updateService(e.id, payload) : this.api.createService(payload)).subscribe({
      next: () => { this.saving.set(false); this.editing.set(null); this.notice.set('Service saved.'); this.load(); },
      error: (err: unknown) => {
        this.saving.set(false);
        const fe = fieldErrors(err);
        this.formError.set(Object.keys(fe).length ? Object.entries(fe).map(([k, m]) => k + ': ' + m).join('; ') : problemMessage(err));
      },
    });
  }

  protected toggleActive(s: ServiceItem): void {
    const payload: ServicePayload = { categoryId: s.categoryId, name: s.name, description: s.description, price: s.price, durationMinutes: s.durationMinutes, imageUrl: s.imageUrl, active: !s.active, sortOrder: s.sortOrder };
    this.api.updateService(s.id, payload).subscribe({
      next: () => { this.notice.set(s.active ? 'Service deactivated (hidden from the website and booking).' : 'Service activated.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected remove(s: ServiceItem): void {
    if (!confirm('Delete "' + s.name + '"? This cannot be undone. (Services with appointments must be deactivated instead.)')) return;
    this.api.deleteService(s.id).subscribe({
      next: () => { this.notice.set('Service deleted.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  // ---- categories
  protected editCategory(c: Category | null): void {
    this.editingCategory.set(c ? c.id : '');
    this.catForm.reset({ name: c?.name ?? '', description: c?.description ?? '', sortOrder: c?.sortOrder ?? this.categories().length + 1 });
  }

  protected saveCategory(): void {
    if (this.catForm.invalid) { this.catForm.markAllAsTouched(); return; }
    const id = this.editingCategory();
    const v = this.catForm.getRawValue();
    this.api.saveCategory({ id: id || undefined, name: v.name.trim(), description: v.description.trim() || null, sortOrder: v.sortOrder }).subscribe({
      next: () => { this.editingCategory.set(null); this.notice.set('Category saved.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected removeCategory(c: Category): void {
    if (!confirm('Delete category "' + c.name + '"?')) return;
    this.api.deleteCategory(c.id).subscribe({
      next: () => { this.notice.set('Category deleted.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected money(v: number): string { return formatPrice(v); }
  protected price(s: ServiceItem): string { return formatPrice(s.price); }
  protected duration(m: number): string { return formatDuration(m); }
  protected setImage(url: string | null): void { this.form.controls.imageUrl.setValue(url); }
}
