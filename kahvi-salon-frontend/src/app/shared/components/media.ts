import { Component, computed, input } from '@angular/core';

/** An image, or an elegant monogram placeholder when no photo has been uploaded yet. */
@Component({
  selector: 'app-media',
  template: '@if (src()) { <img [src]="src()" [alt]="alt()" loading="lazy"> } @else { <div class="ph" role="img" [attr.aria-label]="alt()">{{ initial() }}</div> }',
  styles: [':host { display: block; width: 100%; height: 100%; }'],
})
export class Media {
  readonly src = input<string | null | undefined>(null);
  readonly alt = input('');
  readonly label = input('K');
  protected readonly initial = computed(() => (this.label() || 'K').trim().charAt(0).toUpperCase());
}
