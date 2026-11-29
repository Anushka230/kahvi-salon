import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { GalleryCategory, GalleryPhoto } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { Alert } from '../../../shared/components/alert';
import { ImageUpload } from '../../../shared/components/image-upload';

export const GALLERY_CATEGORIES: { value: GalleryCategory; label: string }[] = [
  { value: 'HAIRCUTS', label: 'Haircuts' }, { value: 'HAIR_COLORING', label: 'Hair Coloring' }, { value: 'HIGHLIGHTS', label: 'Highlights' },
  { value: 'BALAYAGE', label: 'Balayage' }, { value: 'HAIR_TRANSFORMATIONS', label: 'Hair Transformations' }, { value: 'STYLING', label: 'Styling' },
  { value: 'FACIALS', label: 'Facials' }, { value: 'NAILS', label: 'Nails' }, { value: 'MAKEUP', label: 'Makeup' },
  { value: 'MASSAGE', label: 'Massage' }, { value: 'THREADING_WAXING', label: 'Threading & Waxing' },
];

@Component({
  selector: 'app-admin-gallery',
  imports: [ReactiveFormsModule, Alert, ImageUpload],
  template: '<h1>Gallery</h1><p class="muted">Upload photographs of your work. Only upload photos you have the right to publish (and clients\' permission where they are identifiable).</p><app-alert [message]="error()" /><app-alert kind="success" [message]="notice()" /><div class="panel"><h2>{{ editingId() ? \'Edit photo\' : \'Add a photo\' }}</h2><form [formGroup]="form" (ngSubmit)="save()" novalidate><div class="form-grid"><div class="field full"><span class="field-label">Image</span><app-image-upload [value]="form.controls.imageUrl.value" label="gallery photo" (valueChange)="form.controls.imageUrl.setValue($event ?? \'\')" /></div><div class="field"><label for="g-cat">Category</label><select id="g-cat" formControlName="category">@for (c of categories; track c.value) { <option [value]="c.value">{{ c.label }}</option> }</select></div><div class="field"><label for="g-title">Caption (optional)</label><input id="g-title" type="text" formControlName="title"></div></div><div class="row"><button class="btn btn--primary btn--sm" type="submit" [disabled]="form.invalid || saving()">{{ editingId() ? \'Save changes\' : \'Add to gallery\' }}</button>@if (editingId()) { <button class="btn btn--outline btn--sm" type="button" (click)="reset()">Cancel</button> }</div></form></div><div class="gallery-preview" style="grid-template-columns:repeat(auto-fill,minmax(180px,1fr))">@for (p of photos(); track p.id) {<div><div class="tile"><img [src]="p.imageUrl" [alt]="p.title || p.category"></div><div class="muted" style="font-size:.8rem;margin:.3rem 0">{{ p.title || p.category }}</div><div class="actions"><button class="btn btn--outline btn--sm" type="button" (click)="edit(p)">Edit</button><button class="btn btn--danger btn--sm" type="button" (click)="remove(p)">Delete</button></div></div>} @empty { <p class="empty" style="grid-column:1/-1">No photos yet.</p> }</div>',
  styles: [':host { display: block; } .gallery-preview > :first-child { grid-column: auto; grid-row: auto; }'],
})
export class AdminGallery {
  private readonly api = inject(AdminApi);
  private readonly fb = inject(FormBuilder);

  protected readonly categories = GALLERY_CATEGORIES;
  protected readonly photos = signal<GalleryPhoto[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly editingId = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    category: ['HAIRCUTS' as GalleryCategory, Validators.required],
    title: [''],
    imageUrl: ['', Validators.required],
  });

  constructor() { this.load(); }

  private load(): void {
    this.api.gallery().subscribe({ next: (p) => this.photos.set(p), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected reset(): void { this.editingId.set(null); this.form.reset({ category: 'HAIRCUTS', title: '', imageUrl: '' }); }

  protected edit(p: GalleryPhoto): void {
    this.editingId.set(p.id);
    this.form.reset({ category: p.category, title: p.title ?? '', imageUrl: p.imageUrl });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  protected save(): void {
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.api.saveGalleryPhoto({ id: this.editingId() ?? undefined, category: v.category, title: v.title.trim() || null, imageUrl: v.imageUrl, sortOrder: 0 }).subscribe({
      next: () => { this.saving.set(false); this.notice.set('Gallery updated.'); this.reset(); this.load(); },
      error: (e: unknown) => { this.saving.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected remove(p: GalleryPhoto): void {
    if (!confirm('Delete this photo from the gallery?')) return;
    this.api.deleteGalleryPhoto(p.id).subscribe({
      next: () => { this.notice.set('Photo deleted.'); this.load(); },
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }
}
