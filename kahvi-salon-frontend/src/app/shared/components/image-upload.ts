import { Component, inject, input, output, signal } from '@angular/core';

import { AdminApi } from '../../core/services/admin-api.service';
import { problemMessage } from '../../core/util/errors';
import { Media } from './media';

/** Uploads an image through the admin API and reports the resulting URL. */
@Component({
  selector: 'app-image-upload',
  imports: [Media],
  template: '<div class="row"><div class="thumb" style="overflow:hidden"><app-media [src]="value()" alt="Preview" [label]="label()" /></div><div><input type="file" accept="image/jpeg,image/png,image/webp" (change)="onFile($event)" [attr.aria-label]="\'Upload image for \' + label()">@if (busy()) { <span class="muted">Uploading…</span> }@if (error()) { <div class="field__error" role="alert">{{ error() }}</div> }@if (value()) { <button type="button" class="link-btn" (click)="valueChange.emit(null)">Remove image</button> }</div></div>',
})
export class ImageUpload {
  private readonly api = inject(AdminApi);
  readonly value = input<string | null>(null);
  readonly label = input('Image');
  readonly valueChange = output<string | null>();
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected onFile(ev: Event): void {
    const file = (ev.target as HTMLInputElement).files?.[0];
    if (!file) return;
    this.error.set(null);
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) { this.error.set('Please choose a JPEG, PNG or WebP image.'); return; }
    if (file.size > 5 * 1024 * 1024) { this.error.set('Image must be smaller than 5 MB.'); return; }
    this.busy.set(true);
    this.api.upload(file).subscribe({
      next: (r) => { this.busy.set(false); this.valueChange.emit(r.url); },
      error: (e: unknown) => { this.busy.set(false); this.error.set(problemMessage(e)); },
    });
  }
}
