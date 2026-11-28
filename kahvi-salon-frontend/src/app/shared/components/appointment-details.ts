import { Component, input } from '@angular/core';

import { AppointmentView } from '../../core/models/api.models';
import { formatDuration, formatSalonDate, formatSalonTime, paymentSummary } from '../../core/util/format';
import { Price } from './price';

@Component({
  selector: 'app-appointment-details',
  imports: [Price],
  template: '<dl class="detail-list"><dt>Appointment ID</dt><dd>{{ a().referenceNumber }}</dd><dt>Status</dt><dd><span class="badge badge--{{ a().status }}">{{ a().status }}</span></dd><dt>Name</dt><dd>{{ a().customerName }}</dd><dt>Service</dt><dd>{{ a().serviceName }} ({{ duration() }})</dd><dt>Stylist</dt><dd>{{ a().staffName }}</dd><dt>Date</dt><dd>{{ date() }}</dd><dt>Time</dt><dd>{{ time() }} (salon time, Chicago)</dd><dt>Estimated price</dt><dd><app-price [value]="a().estimatedPrice" /></dd><dt>Payment</dt><dd>{{ payment() }}</dd>@if (a().specialRequests) { <dt>Special requests</dt><dd>{{ a().specialRequests }}</dd> }</dl>',
})
export class AppointmentDetails {
  readonly a = input.required<AppointmentView>();
  protected payment(): string { return paymentSummary(this.a().paymentMethod, this.a().paymentStatus); }
  protected duration(): string { return formatDuration(this.a().durationMinutes); }
  protected date(): string { return formatSalonDate(this.a().startsAt); }
  protected time(): string { return formatSalonTime(this.a().startsAt); }
}
