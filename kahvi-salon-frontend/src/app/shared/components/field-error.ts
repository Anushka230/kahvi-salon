import { Component, input } from '@angular/core';
import { AbstractControl } from '@angular/forms';

/** Shows the first validation message for a control once it has been touched. */
@Component({
  selector: 'app-field-error',
  template: '@if (control().invalid && (control().touched || control().dirty)) { <span class="field__error" [id]="id()" role="alert">{{ message() }}</span> }',
})
export class FieldError {
  readonly control = input.required<AbstractControl>();
  readonly id = input('');
  readonly labels = input<Record<string, string>>({});

  protected message(): string {
    const e = this.control().errors ?? {};
    const custom = this.labels();
    for (const key of Object.keys(e)) if (custom[key]) return custom[key];
    if (e['required']) return 'This field is required.';
    if (e['email']) return 'Enter a valid email address.';
    if (e['phone']) return 'Enter a valid mobile number, e.g. (630) 555-0142.';
    if (e['minlength']) return 'Please enter at least ' + e['minlength'].requiredLength + ' characters.';
    if (e['maxlength']) return 'Please keep this under ' + e['maxlength'].requiredLength + ' characters.';
    return 'Please check this field.';
  }
}
