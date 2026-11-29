import { EMPTY, Observable, catchError, filter, switchMap, timer } from 'rxjs';

import { AppointmentView } from '../models/api.models';
import { PublicApi } from '../services/public-api.service';
import { formatSalonDateTime, paymentSummary } from './format';

/** How often an open customer page re-checks its appointment (so changes made by the salon appear without a reload). */
export const APPOINTMENT_POLL_MS = 15_000;

/** Re-reads one appointment every few seconds while the tab is visible. Needs the reference number AND booking phone, like any lookup. */
export function pollAppointment(api: PublicApi, reference: string, phone: string, everyMs = APPOINTMENT_POLL_MS): Observable<AppointmentView> {
  return timer(everyMs, everyMs).pipe(
    filter(() => typeof document === 'undefined' || document.visibilityState !== 'hidden'),
    switchMap(() => api.lookup(reference, phone).pipe(catchError(() => EMPTY))),
  );
}

/** A plain-language sentence describing what the salon just changed, or null if nothing user-visible changed. */
export function describeChange(prev: AppointmentView, next: AppointmentView): string | null {
  if (prev.status !== next.status) {
    switch (next.status) {
      case 'CONFIRMED': return 'Good news: the salon confirmed your appointment.';
      case 'COMPLETED': return 'Your appointment is marked completed. Thank you for visiting!';
      case 'NO_SHOW': return 'The salon marked this appointment as missed (no-show).';
      case 'CANCELLED':
        return next.cancelledBy === 'SYSTEM' ? 'This booking expired because the online payment was not completed.'
          : next.cancelledBy === 'CUSTOMER' ? 'This appointment was cancelled.' : 'The salon cancelled this appointment.';
      default: break;
    }
  }
  if (prev.startsAt !== next.startsAt) return 'The salon changed your appointment time to ' + formatSalonDateTime(next.startsAt) + '.';
  if (prev.staffName !== next.staffName) return 'Your specialist is now ' + next.staffName + '.';
  if (prev.paymentStatus !== next.paymentStatus) return 'Payment update: ' + paymentSummary(next.paymentMethod, next.paymentStatus) + '.';
  return null;
}
