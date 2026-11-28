import { Component, input } from '@angular/core';

@Component({
  selector: 'app-alert',
  template: '@if (message()) { <div class="alert alert--{{ kind() }}" [attr.role]="kind() === \'error\' ? \'alert\' : \'status\'">{{ message() }}</div> }',
})
export class Alert {
  readonly message = input<string | null | undefined>(null);
  readonly kind = input<'error' | 'success' | 'info' | 'warn'>('error');
}
