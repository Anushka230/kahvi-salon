import { AppointmentView } from '../models/api.models';

export const LAST_BOOKING_KEY = 'kahvi.lastBooking';

export interface StoredBooking { appointment: AppointmentView; phone: string; }

export function saveLastBooking(b: StoredBooking): void {
  try { sessionStorage.setItem(LAST_BOOKING_KEY, JSON.stringify(b)); } catch { /* storage unavailable */ }
}

export function readLastBooking(): StoredBooking | null {
  try {
    const raw = sessionStorage.getItem(LAST_BOOKING_KEY);
    return raw ? (JSON.parse(raw) as StoredBooking) : null;
  } catch {
    return null;
  }
}
