import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { Review } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { Alert } from '../../../shared/components/alert';
import { FieldError } from '../../../shared/components/field-error';

@Component({
  selector: 'app-admin-reviews',
  imports: [ReactiveFormsModule, Alert, FieldError],
  template: '<h1>Customer reviews</h1><p class="muted">Only add <strong>genuine</strong> reviews from real customers, with their permission (for example reviews you have received on Google, Facebook or in person). Reviews are shown on the home page; until at least one is published, clearly-marked placeholders are shown instead.</p><app-alert [message]="error()" /><app-alert kind="success" [message]="notice()" /><div class="panel"><h2>{{ editingId() ? \'Edit review\' : \'Add a review\' }}</h2><form [formGroup]="form" (ngSubmit)="save()" novalidate><div class="form-grid"><div class="field"><label for="r-name">Customer name (first name and initial is fine)</label><input id="r-name" type="text" formControlName="authorName"><app-field-error [control]="form.controls.authorName" /></div><div class="field"><label for="r-rating">Rating</label><select id="r-rating" formControlName="rating"><option [ngValue]="5">5 stars</option><option [ngValue]="4">4 stars</option><option [ngValue]="3">3 stars</option><option [ngValue]="2">2 stars</option><option [ngValue]="1">1 star</option></select></div><div class="field full"><label for="r-text">Review text (exactly as the customer wrote it)</label><textarea id="r-text" formControlName="text"></textarea><app-field-error [control]="form.controls.text" /></div><div class="field"><label for="r-source">Where it came from (optional)</label><input id="r-source" type="text" formControlName="source" placeholder="Google, Facebook, in person…"></div></div><label class="checkbox"><input type="checkbox" formControlName="published"><span>Show on the website</span></label><div class="row"><button class="btn btn--primary btn--sm" type="submit" [disabled]="saving()">{{ editingId() ? \'Save changes\' : \'Add review\' }}</button>@if (editingId()) { <button class="btn btn--outline btn--sm" type="button" (click)="reset()">Cancel</button> }</div></form></div><div class="table-wrap"><table class="data"><thead><tr><th>Customer</th><th>Rating</th><th>Review</th><th>Source</th><th>Status</th><th>Actions</th></tr></thead><tbody>@for (r of reviews(); track r.id) {<tr><td>{{ r.authorName }}</td><td>{{ stars(r.rating) }}</td><td style="max-width:420px">{{ r.text }}</td><td>{{ r.source || \'—\' }}</td><td><span class="badge" [class.badge--COMPLETED]="r.published">{{ r.published ? \'Published\' : \'Hidden\' }}</span></td><td><div class="actions"><button class="btn btn--outline btn--sm" type="button" (click)="edit(r)">Edit</button><button class="btn btn--danger btn--sm" type="button" (click)="remove(r)">Delete</button></div></td></tr>} @empty { <tr><td colspan="6" class="center muted">No reviews yet.</td></tr> }</tbody></table></div>',
})
export class AdminReviews {
  private readonly api = inject(AdminApi);
  private readonly fb = inject(FormBuilder);

  protected readonly reviews = signal<Review[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly saving = signal(false);
  protected readonly editingId = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    authorName: ['', [Validators.required, Validators.maxLength(100)]],
    rating: [5, [Validators.required, Validators.min(1), Validators.max(5)]],
    text: ['', [Validators.required, Validators.maxLength(1500)]],
    source: [''],
    published: [true],
  });

  constructor() { this.load(); }

  private load(): void {
    this.api.reviews().subscribe({ next: (r) => this.reviews.set(r), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected stars(n: number): string { return '★'.repeat(n) + '☆'.repeat(5 - n); }

  protected reset(): void {
    this.editingId.set(null);
    this.form.reset({ authorName: '', rating: 5, text: '', source: '', published: true });
  }

  protected edit(r: Review): void {
    this.editingId.set(r.id);
    this.form.reset({ authorName: r.authorName, rating: r.rating, text: r.text, source: r.source ?? '', published: r.published });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  protected save(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.api.saveReview({ id: this.editingId() ?? undefined, authorName: v.authorName.trim(), rating: Number(v.rating), text: v.text.trim(), source: v.source.trim() || null, published: v.published }).subscribe({
      next: () => { this.saving.set(false); this.notice.set('Review saved.'); this.reset(); this.load(); },
      error: (e: unknown) => { this.saving.set(false); this.error.set(problemMessage(e)); },
    });
  }

  protected remove(r: Review): void {
    if (!confirm('Delete this review?')) return;
    this.api.deleteReview(r.id).subscribe({ next: () => { this.notice.set('Review deleted.'); this.load(); }, error: (e: unknown) => this.error.set(problemMessage(e)) });
  }
}
