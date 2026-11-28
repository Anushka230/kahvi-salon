import { Component, inject, signal } from '@angular/core';

import { ContactMessage, Page, SmsLog } from '../../../core/models/api.models';
import { AdminApi } from '../../../core/services/admin-api.service';
import { problemMessage } from '../../../core/util/errors';
import { formatSalonDateTime } from '../../../core/util/format';
import { Alert } from '../../../shared/components/alert';

@Component({
  selector: 'app-admin-inbox',
  imports: [Alert],
  template: '<h1>Messages &amp; SMS</h1><div class="admin-tabs" role="tablist"><button type="button" role="tab" [class.is-active]="tab() === \'messages\'" (click)="tab.set(\'messages\')">Contact messages</button><button type="button" role="tab" [class.is-active]="tab() === \'sms\'" (click)="tab.set(\'sms\')">SMS log</button></div><app-alert [message]="error()" />@if (tab() === \'messages\') {<div class="table-wrap"><table class="data"><thead><tr><th>Received</th><th>From</th><th>Message</th><th></th></tr></thead><tbody>@for (m of messages(); track m.id) { <tr><td>{{ when(m.createdAt) }}</td><td>{{ m.name }}<br><a [href]="\'mailto:\' + m.email">{{ m.email }}</a>@if (m.phone) { <br>{{ m.phone }} }</td><td style="max-width:420px;white-space:pre-wrap">{{ m.message }}</td><td>@if (!m.handled) { <button class="btn btn--outline btn--sm" type="button" (click)="handled(m)">Mark handled</button> } @else { <span class="badge badge--COMPLETED">Handled</span> }</td></tr> } @empty { <tr><td colspan="4" class="center muted">No messages yet.</td></tr> }</tbody></table></div>} @else {<div class="table-wrap"><table class="data"><thead><tr><th>When</th><th>Type</th><th>To</th><th>Booking</th><th>Status</th><th>Provider ref</th><th>Details</th></tr></thead><tbody>@for (l of logs()?.content; track l.id) { <tr><td>{{ when(l.createdAt) }}</td><td>{{ l.messageType }}</td><td>{{ l.recipient }}</td><td>{{ l.appointmentReference || \'—\' }}</td><td><span class="badge badge--{{ l.status }}">{{ l.status }}</span></td><td>{{ l.providerReference || \'—\' }}</td><td>@if (l.errorDetails) { {{ l.errorDetails }} } @if (l.attempts > 1) { <span class="muted"> ({{ l.attempts }} attempts)</span> }</td></tr> } @empty { <tr><td colspan="7" class="center muted">No SMS activity yet.</td></tr> }</tbody></table>@if (logs(); as p) { <div class="pager"><span>Page {{ p.page + 1 }} of {{ p.totalPages || 1 }}</span><span class="row"><button class="btn btn--outline btn--sm" type="button" [disabled]="p.page === 0" (click)="loadLogs(p.page - 1)">Previous</button><button class="btn btn--outline btn--sm" type="button" [disabled]="p.page + 1 >= p.totalPages" (click)="loadLogs(p.page + 1)">Next</button></span></div> }</div>}',
})
export class AdminInbox {
  private readonly api = inject(AdminApi);
  protected readonly tab = signal<'messages' | 'sms'>('messages');
  protected readonly messages = signal<ContactMessage[]>([]);
  protected readonly logs = signal<Page<SmsLog> | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.api.messages().subscribe({ next: (m) => this.messages.set(m), error: (e: unknown) => this.error.set(problemMessage(e)) });
    this.loadLogs(0);
  }

  protected loadLogs(page: number): void {
    this.api.smsLogs(page).subscribe({ next: (p) => this.logs.set(p), error: (e: unknown) => this.error.set(problemMessage(e)) });
  }

  protected handled(m: ContactMessage): void {
    this.api.markHandled(m.id).subscribe({
      next: () => this.messages.update((list) => list.map((x) => (x.id === m.id ? { ...x, handled: true } : x))),
      error: (e: unknown) => this.error.set(problemMessage(e)),
    });
  }

  protected when(iso: string): string { return formatSalonDateTime(iso); }
}
