/** Brand chart palette (brown / gold family plus muted accents) shared by every dashboard chart. */
export const PALETTE = ['#3a281d', '#c9a66b', '#2e6b3a', '#a58446', '#6b5444', '#9b2c2c', '#8aa1b1'];
export const BRAND = { dark: '#3a281d', gold: '#c9a66b', goldDark: '#a58446', good: '#2e6b3a', bad: '#9b2c2c' };

/** Guards against spreadsheet formula injection: a cell that starts with = + - @ is read as a formula by Excel. */
function cell(v: unknown): string {
  let s = v === null || v === undefined ? '' : String(v);
  if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
  return '"' + s.replace(/"/g, '""') + '"';
}

/** Downloads rows as a CSV file that opens directly in Excel (UTF-8 with BOM). */
export function downloadCsv(filename: string, headers: string[], rows: unknown[][]): void {
  const body = [headers, ...rows].map((r) => r.map(cell).join(',')).join('\r\n');
  const blob = new Blob(['﻿' + body], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

/** Short, consistent date for tables: "Dec 1, 2026". Works for ISO dates and timestamps; shown in the salon's timezone. */
export function shortDate(iso: string | null | undefined): string {
  if (!iso) return '-';
  const d = iso.length <= 10 ? new Date(iso + 'T12:00:00Z') : new Date(iso);
  return d.toLocaleDateString('en-US', { timeZone: iso.length <= 10 ? 'UTC' : 'America/Chicago', month: 'short', day: 'numeric', year: 'numeric' });
}
