import { AbstractControl, ValidationErrors } from '@angular/forms';

/** Accepts 10-digit US/Canada numbers and +country-code numbers; the server normalises to E.164 and re-validates. */
export function phoneValidator(control: AbstractControl): ValidationErrors | null {
  const v = String(control.value ?? '').trim();
  if (!v) return null; // use Validators.required to make it mandatory
  const digits = v.replace(/\D/g, '');
  const ok = v.startsWith('+') ? digits.length >= 8 && digits.length <= 15 : digits.length === 10 || (digits.length === 11 && digits.startsWith('1'));
  return ok ? null : { phone: true };
}
