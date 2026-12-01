import { Component, computed, inject, signal } from '@angular/core';

import { PosImportBatch, PosMeta, PosImportPreview, PosImportResult } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { downloadCsv, shortDate } from '../../../core/util/export';

type State = 'uploading' | 'ready' | 'already' | 'nothing' | 'invalid' | 'importing' | 'imported' | 'failed' | 'removed';
interface Item { id: number; file: File; state: State; preview: PosImportPreview | null; result: PosImportResult | null; error: string | null; showRows: boolean; }

const MAX_BYTES = 20 * 1024 * 1024;
const LABEL: Record<State, string> = {
  uploading: 'Checking…', ready: 'Ready to import', already: 'Already imported', nothing: 'Nothing new', invalid: 'Not importable',
  importing: 'Importing…', imported: 'Imported', failed: 'Failed', removed: 'Removed',
};

/**
 * Excel Data Import: drop files, check the preview and validation summary, then confirm. Nothing is written until a file is
 * confirmed, and only to the imported-history tables (never bookings or payments).
 */
@Component({
  selector: 'app-excel-import',
  template: `
    <div class="row"><h1 style="margin:0">Excel Data Import</h1></div>
    <p class="muted">Upload the salon's Excel exports (appointment data, call log, and the services reports by stylist, hour and customer). Each file is checked first;
      nothing is imported until you confirm it. Rows already in the database are never changed or counted twice.</p>

    <div class="dz" [class.is-over]="over()" role="button" tabindex="0" aria-label="Upload Excel files"
         (dragover)="$event.preventDefault(); over.set(true)" (dragleave)="over.set(false)" (drop)="onDrop($event)"
         (click)="picker.click()" (keydown.enter)="picker.click()" (keydown.space)="$event.preventDefault(); picker.click()">
      <div class="dz__icon" aria-hidden="true">&#8682;</div>
      <strong>Drag and drop Excel files here</strong>
      <span class="muted">or click to choose &middot; .xlsx and .xls &middot; several files at once &middot; up to 20 MB each</span>
      <input #picker type="file" multiple accept=".xlsx,.xls" hidden (change)="onPick($event)">
    </div>
    @if (notice()) { <p class="alert alert--error" role="alert">{{ notice() }}</p> }

    @if (items().length) {
      <section class="panel">
        <div class="dash-row">
          <h2>Files</h2>
          <div class="dash-nav">
            <span class="muted">{{ summary() }}</span>
            <button class="btn btn--dark btn--sm" type="button" [disabled]="!readyItems().length || busy()" (click)="askAll()">Import all ready files</button>
          </div>
        </div>
        @for (it of items(); track it.id) {
          <article class="fcard" [class.is-bad]="it.state === 'invalid' || it.state === 'failed'" [class.is-ok]="it.state === 'imported'">
            <div class="fcard__head">
              <div><strong>{{ it.file.name }}</strong><br><span class="muted">{{ size(it.file.size) }}@if (it.preview?.sourceLabel) { &middot; {{ it.preview!.sourceLabel }} }</span></div>
              <span class="badge" [class.badge--COMPLETED]="it.state === 'imported' || it.state === 'ready'" [class.badge--CANCELLED]="it.state === 'invalid' || it.state === 'failed'" [class.badge--PENDING]="it.state === 'already' || it.state === 'nothing' || it.state === 'importing' || it.state === 'uploading'">{{ label(it.state) }}</span>
            </div>
            @if (it.state === 'uploading' || it.state === 'importing') { <div class="spinner spinner--sm" role="status" aria-label="Working"></div> }
            @if (it.error) { <p class="alert alert--error" role="alert">{{ it.error }}</p> }
            @if (it.preview; as p) {
              <p class="muted fmsg">{{ p.message }}</p>
              @if (p.source) {
                <div class="mini-stats">
                  <div><span>Rows read</span><strong>{{ p.rowsRead }}</strong></div>
                  <div><span>{{ p.source === 'APPOINTMENTS' ? 'Appointments' : 'Records' }}</span><strong>{{ p.records }}</strong></div>
                  <div class="is-money"><span>To import</span><strong>{{ p.rowsToImport }}</strong></div>
                  <div><span>Duplicates</span><strong>{{ p.duplicateRows }}</strong></div>
                  <div><span>Failed</span><strong>{{ p.failedRows }}</strong></div>
                  <div><span>Dates</span><strong class="fdate">{{ p.dateFrom ? day(p.dateFrom) + (p.dateTo && p.dateTo !== p.dateFrom ? ' to ' + day(p.dateTo) : '') : '-' }}</strong></div>
                </div>
              }
              @if (p.issues.length) {
                <details class="fdetails"><summary>Validation notes ({{ p.issues.length }})</summary>
                  <ul>@for (i of p.issues; track i.message) { <li>{{ i.message }}: <strong>{{ i.count }}</strong></li> }</ul>
                </details>
              }
              @if (p.sampleRows.length) {
                <details class="fdetails" [open]="it.showRows"><summary>Preview of the first {{ p.sampleRows.length }} rows to import</summary>
                  <div class="table-wrap"><table class="data">
                    <thead><tr>@for (c of p.sampleColumns; track c) { <th>{{ c }}</th> }</tr></thead>
                    <tbody>@for (r of p.sampleRows; track $index) { <tr>@for (v of r; track $index) { <td>{{ v }}</td> }</tr> }</tbody>
                  </table></div>
                  <p class="muted note">Phone numbers are masked here. Full numbers are stored for admins only.</p>
                </details>
              }
            }
            @if (it.result; as r) { <p class="fok">Imported {{ r.rowsLoaded }} rows ({{ r.rowsDuplicate }} duplicates skipped, {{ r.rowsFailed }} failed). All counts were checked against the database.</p> }
            <div class="fcard__actions">
              @if (it.state === 'ready') { <button class="btn btn--dark btn--sm" type="button" [disabled]="busy()" (click)="askOne(it)">Import this file</button> }
              @if (it.state !== 'uploading' && it.state !== 'importing' && it.state !== 'imported') { <button class="btn btn--outline btn--sm" type="button" [disabled]="busy()" (click)="remove(it)">Remove</button> }
            </div>
          </article>
        }
      </section>
    }

    @if (confirming(); as list) {
      <div class="modal-backdrop" (click)="confirming.set(null)">
        <div class="modal" role="dialog" aria-modal="true" aria-labelledby="imp-title" (click)="$event.stopPropagation()">
          <h2 id="imp-title">Import {{ list.length === 1 ? 'this file' : list.length + ' files' }}?</h2>
          <ul>@for (it of list; track it.id) { <li><strong>{{ it.file.name }}</strong>: {{ it.preview!.rowsToImport }} rows ({{ it.preview!.duplicateRows }} duplicates and {{ it.preview!.failedRows }} failed rows are skipped)</li> }</ul>
          <p class="muted">This adds history records only. It does not create bookings or payments, and nothing that is already in the database is changed. This cannot be undone from the dashboard.</p>
          <div class="modal__actions">
            <button class="btn btn--outline btn--sm" type="button" (click)="confirming.set(null)">Cancel</button>
            <button class="btn btn--dark btn--sm" type="button" (click)="runImport(list)">Confirm import</button>
          </div>
        </div>
      </div>
    }

    <section class="panel">
      <div class="dash-row"><h2>Data stored in the database</h2><span class="muted">Counted live from the imported-history tables</span></div>
      @if (stored(); as m) {
        <div class="mini-stats">
          <div><span>Appointments</span><strong>{{ m.appointments }}</strong></div>
          <div><span>Customers</span><strong>{{ m.customers }}</strong></div>
          <div><span>Call records</span><strong>{{ m.calls }}</strong></div>
          <div><span>Service lines</span><strong>{{ m.serviceLines }}</strong></div>
          <div><span>Appointments from</span><strong class="fdate">{{ m.firstAppointmentDate ? day(m.firstAppointmentDate) : '-' }}</strong></div>
          <div><span>Appointments to</span><strong class="fdate">{{ m.lastAppointmentDate ? day(m.lastAppointmentDate) : '-' }}</strong></div>
        </div>
      } @else { <p class="muted">Loading…</p> }
    </section>

    <section class="panel">
      <div class="dash-row"><h2>Import history</h2>
        <div class="dash-nav"><button class="btn btn--outline btn--sm" type="button" (click)="loadHistory()">Refresh</button><button class="btn btn--dark btn--sm" type="button" [disabled]="!history().length" (click)="exportHistory()">Export CSV</button></div>
      </div>
      @if (historyError()) { <p class="alert alert--error" role="alert">{{ historyError() }}</p> }
      <div class="table-wrap"><table class="data">
        <thead><tr><th>File</th><th>Type</th><th class="num">Total records</th><th class="num">Imported</th><th class="num">Failed</th><th class="num">Duplicates</th><th class="num">Skipped</th><th>Import date</th><th>Status</th><th>By</th></tr></thead>
        <tbody>
          @for (b of history(); track b.id) {
            <tr>
              <td>{{ b.fileName }}</td><td>{{ typeLabel(b.source) }}</td>
              <td class="num">{{ b.rowsRead || '-' }}</td><td class="num">{{ b.rowsLoaded }}</td><td class="num">{{ b.rowsFailed }}</td><td class="num">{{ b.rowsDuplicate }}</td><td class="num">{{ other(b) }}</td>
              <td>{{ day(b.importedAt) }}</td>
              <td><span class="badge" [class.badge--COMPLETED]="b.status === 'IMPORTED'" [class.badge--CANCELLED]="b.status === 'FAILED'" [title]="b.notes || ''">{{ b.status === 'IMPORTED' ? 'Imported' : b.status === 'FAILED' ? 'Failed (rolled back)' : b.status }}</span></td>
              <td>{{ b.via === 'CLI' ? 'Import script' : (b.importedBy || '-') }}</td>
            </tr>
          } @empty { <tr><td colspan="10" class="center muted">{{ historyLoaded() ? 'No Excel files have been imported yet.' : 'Loading…' }}</td></tr> }
        </tbody>
      </table></div>
      <p class="muted note">Skipped = rows that were neither imported, duplicates nor failures (for example lunch and closed-day placeholders). A failed confirmation is rolled back completely.</p>
    </section>
  `,
  styles: [`
    .dz { display: flex; flex-direction: column; align-items: center; gap: .3rem; text-align: center; padding: 2.2rem 1rem; margin: 1rem 0; border: 2px dashed var(--champagne-dark); border-radius: 10px; background: #fff; cursor: pointer; transition: background .2s, border-color .2s; }
    .dz:hover, .dz.is-over { background: #fbf4e6; border-color: var(--brown); }
    .dz__icon { font-size: 2.2rem; color: var(--champagne-dark); line-height: 1; }
    .fcard { border: 1px solid var(--line); border-radius: 8px; padding: 1rem 1.2rem; margin-bottom: 1rem; background: #fffdf9; }
    .fcard.is-bad { border-color: #e0b4b4; } .fcard.is-ok { border-color: #b9d8bf; }
    .fcard__head { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .fcard__actions { display: flex; gap: .5rem; flex-wrap: wrap; margin-top: .7rem; }
    .fmsg { margin: .5rem 0; } .fok { color: var(--success); margin: .5rem 0 0; }
    .fdate { font-size: 1rem !important; font-family: var(--sans); }
    .fdetails { margin-top: .6rem; } .fdetails summary { cursor: pointer; color: var(--brown-soft); }
    .note { font-size: .8rem; margin: .4rem 0 0; }
  `],
})
export class ExcelImport {
  private readonly api = inject(AdminApi);
  private seq = 0;

  protected readonly items = signal<Item[]>([]);
  protected readonly over = signal(false);
  protected readonly notice = signal<string | null>(null);
  protected readonly confirming = signal<Item[] | null>(null);
  protected readonly history = signal<PosImportBatch[]>([]);
  protected readonly historyLoaded = signal(false);
  protected readonly historyError = signal<string | null>(null);
  protected readonly stored = signal<PosMeta | null>(null);

  protected readonly readyItems = computed(() => this.items().filter((i) => i.state === 'ready'));
  protected readonly busy = computed(() => this.items().some((i) => i.state === 'uploading' || i.state === 'importing'));
  protected readonly summary = computed(() => {
    const r = this.readyItems();
    const rows = r.reduce((a, i) => a + (i.preview?.rowsToImport ?? 0), 0);
    return `${this.items().length} file(s), ${r.length} ready to import (${rows} rows)`;
  });

  constructor() { this.loadHistory(); }

  private loadStored(): void { this.api.posMeta().subscribe({ next: (m) => this.stored.set(m), error: () => undefined }); }

  protected label(s: State): string { return LABEL[s]; }
  protected size(n: number): string { return n >= 1_048_576 ? (n / 1_048_576).toFixed(1) + ' MB' : Math.max(1, Math.round(n / 1024)) + ' KB'; }
  protected day(iso: string): string { return shortDate(iso); }
  protected typeLabel(s: string): string {
    return ({ APPOINTMENTS: 'Appointment data', CALL_LOG: 'Call log', SERVICES_BY_STYLIST: 'Services by stylist', SERVICES_BY_HOUR: 'Services by hour', SERVICES_BY_CUSTOMER: 'Services by customer' } as Record<string, string>)[s] ?? 'Services report';
  }
  protected other(b: PosImportBatch): number { return Math.max(0, b.rowsSkipped - b.rowsDuplicate - b.rowsFailed); }

  // ---------------------------------------------------------------- choosing files
  protected onDrop(e: DragEvent): void { e.preventDefault(); this.over.set(false); this.add(Array.from(e.dataTransfer?.files ?? [])); }
  protected onPick(e: Event): void {
    const input = e.target as HTMLInputElement;
    this.add(Array.from(input.files ?? []));
    input.value = '';
  }

  private add(files: File[]): void {
    this.notice.set(null);
    const rejected: string[] = [];
    const fresh: Item[] = [];
    for (const f of files) {
      if (!/\.(xlsx|xls)$/i.test(f.name)) { rejected.push(f.name + ' (not an Excel file)'); continue; }
      if (f.size > MAX_BYTES) { rejected.push(f.name + ' (over 20 MB)'); continue; }
      if (f.size === 0) { rejected.push(f.name + ' (empty)'); continue; }
      fresh.push({ id: ++this.seq, file: f, state: 'uploading', preview: null, result: null, error: null, showRows: false });
    }
    if (rejected.length) this.notice.set('Not added: ' + rejected.join(', ') + '.');
    if (!fresh.length) return;
    this.items.update((l) => [...l, ...fresh]);
    this.checkNext(fresh);
  }

  /** Files are checked one after another so a big file never competes with the next for memory or bandwidth. */
  private checkNext(queue: Item[]): void {
    const [it, ...rest] = queue;
    if (!it) return;
    this.api.posImportPreview(it.file).subscribe({
      next: (p) => { this.patch(it.id, { preview: p, state: this.stateOf(p) }); this.checkNext(rest); },
      error: (e: unknown) => { this.patch(it.id, { state: 'invalid', error: this.uploadError(e) }); this.checkNext(rest); },
    });
  }

  private uploadError(e: unknown): string {
    const status = (e as { status?: number })?.status;
    if (status === 413) return 'The server refused this file because it is too large.';
    return problemMessage(e);
  }

  private stateOf(p: PosImportPreview): State {
    return p.status === 'READY' ? 'ready' : p.status === 'ALREADY_IMPORTED' ? 'already' : p.status === 'NOTHING_NEW' ? 'nothing' : 'invalid';
  }

  private patch(id: number, change: Partial<Item>): void { this.items.update((l) => l.map((i) => (i.id === id ? { ...i, ...change } : i))); }

  protected remove(it: Item): void {
    if (it.preview?.jobId && it.state === 'ready') this.api.posImportCancel(it.preview.jobId).subscribe({ error: () => undefined });
    this.items.update((l) => l.filter((i) => i.id !== it.id));
  }

  // ---------------------------------------------------------------- importing
  protected askOne(it: Item): void { this.confirming.set([it]); }
  protected askAll(): void { this.confirming.set(this.readyItems()); }

  protected runImport(list: Item[]): void {
    this.confirming.set(null);
    this.importNext([...list]);
  }

  private importNext(queue: Item[]): void {
    const [it, ...rest] = queue;
    if (!it?.preview?.jobId) { this.loadHistory(); return; }
    this.patch(it.id, { state: 'importing', error: null });
    this.api.posImportConfirm(it.preview.jobId).subscribe({
      next: (r) => { this.patch(it.id, { state: 'imported', result: r }); this.importNext(rest); },
      error: (e: unknown) => { this.patch(it.id, { state: 'failed', error: problemMessage(e) }); this.importNext(rest); },
    });
  }

  // ---------------------------------------------------------------- history
  protected loadHistory(): void {
    this.loadStored();
    this.api.posImports().subscribe({
      next: (h) => { this.history.set(h); this.historyLoaded.set(true); this.historyError.set(null); },
      error: (e: unknown) => { this.historyLoaded.set(true); this.historyError.set(problemMessage(e)); },
    });
  }

  protected exportHistory(): void {
    downloadCsv('kahvi-excel-import-history.csv', ['File', 'Type', 'Total records', 'Imported', 'Failed', 'Duplicates', 'Skipped', 'Import date', 'Status', 'By'],
      this.history().map((b) => [b.fileName, this.typeLabel(b.source), b.rowsRead, b.rowsLoaded, b.rowsFailed, b.rowsDuplicate, this.other(b), b.importedAt, b.status, b.via === 'CLI' ? 'Import script' : b.importedBy ?? '']));
  }
}
