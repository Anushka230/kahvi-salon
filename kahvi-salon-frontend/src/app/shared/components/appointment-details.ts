import { Component, input } from '@angular/core';

import { AppointmentView } from '../../core/models/api.models';
import { formatDuration, formatSalonDate, formatSalonTime, paymentSummary, statusMessage } from '../../core/util/format';
import { Price } from './price';

@Component({
  selector: 'app-appointment-details',
  imports: [Price],
  template: '<div class="status-panel status-panel--{{ a().status }}" role="status" aria-live="polite">@if (a().status === \'PENDING\' || a().status === \'CONFIRMED\' || a().status === \'COMPLETED\') {<ol class="status-steps" aria-label="Appointment progress"><li class="is-done"><span>1</span> Requested</li><li [class.is-done]="a().status !== \'PENDING\'"><span>2</span> Confirmed</li><li [class.is-done]="a().status === \'COMPLETED\'"><span>3</span> Completed</li></ol>}<p class="status-panel__msg">{{ message() }}</p></div><dl class="detail-list"><dt>Appointment ID</dt><dd>{{ a().referenceNumber }}</dd><dt>Status</dt><dd><span class="badge badge--{{ a().status }}">{{ a().status }}</span></dd><dt>Name</dt><dd>{{ a().customerName }}</dd><dt>Service</dt><dd>{{ a().serviceName }} ({{ duration() }})</dd><dt>Specialist</dt><dd>{{ a().staffName }}</dd><dt>Date</dt><dd>{{ date() }}</dd><dt>Time</dt><dd>{{ time() }} (salon time, Chicago)</dd><dt>Estimated price</dt><dd><app-price [value]="a().estimatedPrice" /></dd><dt>Payment</dt><dd>{{ payment() }}</dd>@if (a().specialRequests) { <dt>Special requests</dt><dd>{{ a().specialRequests }}</dd> }</dl>',
})
export class AppointmentDetails {
  readonly a = input.required<AppointmentView>();
  protected message(): string { return statusMessage(this.a()); }
  protected payment(): string { return paymentSummary(this.a().paymentMethod, this.a().paymentStatus); }
  protected duration(): string { return formatDuration(this.a().durationMinutes); }
  protected date(): string { return formatSalonDate(this.a().startsAt); }
  protected time(): string { return formatSalonTime(this.a().startsAt); }
}
