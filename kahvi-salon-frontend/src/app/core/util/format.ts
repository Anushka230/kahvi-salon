/** The salon's business timezone. All scheduling is displayed in this zone regardless of the visitor's own. */
export const SALON_TZ = 'America/Chicago';

export const DAY_NAMES = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
export const DAY_SHORT = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export const PRICE_UNAVAILABLE = 'Contact salon for pricing';

export function formatPrice(price: number | null | undefined): string {
  if (price === null || price === undefined) return PRICE_UNAVAILABLE;
  return new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(price);
}

export function formatDuration(minutes: number): string {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  if (h && m) return h + ' hr ' + m + ' min';
  if (h) return h + ' hr';
  return m + ' min';
}

/** "10:00:00" | "10:00" -> "10:00 AM" */
export function formatClock(t: string | null | undefined): string {
  if (!t) return '';
  const [hh, mm] = t.split(':');
  const h = Number(hh);
  const suffix = h >= 12 ? 'PM' : 'AM';
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return h12 + ':' + mm + ' ' + suffix;
}

export function formatSalonDate(iso: string, opts?: Intl.DateTimeFormatOptions): string {
  return new Intl.DateTimeFormat('en-US', opts ?? { weekday: 'long', month: 'long', day: 'numeric', year: 'numeric', timeZone: SALON_TZ }).format(new Date(iso));
}

export function formatSalonTime(iso: string): string {
  return new Intl.DateTimeFormat('en-US', { hour: 'numeric', minute: '2-digit', timeZone: SALON_TZ }).format(new Date(iso));
}

export function formatSalonDateTime(iso: string): string {
  return formatSalonDate(iso, { month: 'short', day: 'numeric', year: 'numeric', timeZone: SALON_TZ }) + ', ' + formatSalonTime(iso);
}

/** Local YYYY-MM-DD for a calendar date (no timezone conversion). */
export function toIsoDate(y: number, m0: number, d: number): string {
  return y + '-' + String(m0 + 1).padStart(2, '0') + '-' + String(d).padStart(2, '0');
}

/** Today's calendar date in the SALON's timezone (not the browser's). */
export function todayInSalon(now: Date = new Date()): { y: number; m0: number; d: number; iso: string } {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: SALON_TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(now);
  const get = (t: string) => Number(parts.find((p) => p.type === t)?.value);
  const y = get('year');
  const m0 = get('month') - 1;
  const d = get('day');
  return { y, m0, d, iso: toIsoDate(y, m0, d) };
}

/** ISO weekday (1=Mon..7=Sun) of a calendar date. */
export function isoWeekday(y: number, m0: number, d: number): number {
  const js = new Date(Date.UTC(y, m0, d)).getUTCDay(); // 0=Sun
  return js === 0 ? 7 : js;
}

/** "2026-12-07" -> "Monday, December 7" (pure calendar date, no timezone shifts). */
export function formatIsoDay(iso: string): string {
  return new Intl.DateTimeFormat('en-US', { weekday: 'long', month: 'long', day: 'numeric', timeZone: 'UTC' }).format(new Date(iso + 'T00:00:00Z'));
}

export function addDaysIso(iso: string, days: number): string {
  const [y, m, d] = iso.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d + days));
  return toIsoDate(dt.getUTCFullYear(), dt.getUTCMonth(), dt.getUTCDate());
}

/** Customer/admin-facing payment wording. */
export function paymentSummary(method: string | undefined, status: string | undefined): string {
  if (status === 'PAID') return method === 'ONLINE_CARD' ? 'Paid online by card' : 'Paid';
  if (status === 'REFUND_DUE') return 'Refund due';
  if (status === 'REFUNDED') return 'Refunded';
  return method === 'ONLINE_CARD' ? 'Awaiting online payment' : 'Pay at the salon';
}

export function paidViaLabel(via: string | null | undefined): string {
  switch (via) {
    case 'ONLINE_CARD': return 'Online (card)';
    case 'CASH': return 'Cash';
    case 'CARD': return 'Card (in salon)';
    case 'OTHER': return 'Other';
    case 'IN_STORE': return 'In salon';
    default: return '—';
  }
}

/** One plain sentence telling the customer where their appointment stands. */
export function statusMessage(a: { status: string; cancelledBy?: string | null; paymentMethod?: string; paymentStatus?: string }): string {
  switch (a.status) {
    case 'PENDING':
      return a.paymentMethod === 'ONLINE_CARD' && a.paymentStatus === 'UNPAID'
        ? 'Waiting for your online payment. After that the salon will confirm your appointment.'
        : 'Waiting for the salon to confirm your appointment.';
    case 'CONFIRMED': return 'Confirmed by the salon. We look forward to seeing you!';
    case 'COMPLETED': return 'Completed. Thank you for visiting!';
    case 'NO_SHOW': return 'Marked as a missed appointment (no-show).';
    case 'CANCELLED':
      return a.cancelledBy === 'CUSTOMER' ? 'You cancelled this appointment.'
        : a.cancelledBy === 'SYSTEM' ? 'This booking expired because the online payment was not completed.'
        : 'The salon cancelled this appointment.';
    default: return '';
  }
}

/** Names that stand in for "nobody" ("Unassigned", "***", "Multiple stylists"…). They are never shown as a stylist in performance views. */
export function isPlaceholderName(name: string | null | undefined): boolean {
  const n = (name ?? '').trim();
  return !n || /^[\W_]*$/.test(n) || /^(unassigned|unknown|any|any available specialist|n\/?a|none|not assigned|multiple stylists|walk-?in|break|lunch)\b/i.test(n);
}
