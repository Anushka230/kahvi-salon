import { Component, computed, input, linkedSignal } from '@angular/core';

/**
 * An image with graceful fallbacks: the photo, then an optional fallback image (e.g. the default salon interior),
 * then an elegant monogram. A photo that fails to load drops to the next step instead of showing a broken icon.
 */
@Component({
  selector: 'app-media',
  template: '@if (shown()) { <img [src]="shown()" [alt]="alt()" loading="lazy" (error)="failed()"> } @else { <div class="ph" role="img" [attr.aria-label]="alt()">{{ initial() }}</div> }',
  styles: [':host { display: block; width: 100%; height: 100%; }'],
})
export class Media {
  readonly src = input<string | null | undefined>(null);
  readonly fallback = input<string | null | undefined>(null);
  readonly alt = input('');
  readonly label = input('K');

  /** 0 = try the photo, 1 = try the fallback, 2 = monogram. Resets whenever the photo changes. */
  private readonly stage = linkedSignal<string | null | undefined, number>({ source: () => this.src(), computation: () => 0 });

  protected readonly shown = computed<string | null>(() => {
    const s = this.stage();
    if (s === 0 && this.src()) return this.src() as string;
    if (s <= 1 && this.fallback()) return this.fallback() as string;
    return null;
  });
  protected readonly initial = computed(() => (this.label() || 'K').trim().charAt(0).toUpperCase());

  protected failed(): void {
    const next = this.stage() === 0 && this.src() ? 1 : 2;
    this.stage.set(next);
  }
}
