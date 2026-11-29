import { AppointmentView } from '../models/api.models';
import { describeChange } from './watch';

const A = (extra: Partial<AppointmentView> = {}): AppointmentView => ({
  referenceNumber: 'KH-ABCDEFGH', status: 'PENDING', serviceName: 'Blowout', staffName: 'Specialist One', startsAt: '2030-01-07T10:00:00-06:00',
  endsAt: '2030-01-07T10:45:00-06:00', durationMinutes: 45, estimatedPrice: null, customerName: 'Jane Doe', smsConsent: false, specialRequests: null,
  paymentMethod: 'PAY_AT_SALON', paymentStatus: 'UNPAID', ...extra,
});

describe('describeChange (what the customer is told when the salon changes something)', () => {
  it('says nothing when nothing changed', () => expect(describeChange(A(), A())).toBeNull());

  it('announces a confirmation, completion and no-show', () => {
    expect(describeChange(A(), A({ status: 'CONFIRMED' }))).toContain('confirmed your appointment');
    expect(describeChange(A({ status: 'CONFIRMED' }), A({ status: 'COMPLETED' }))).toContain('completed');
    expect(describeChange(A({ status: 'CONFIRMED' }), A({ status: 'NO_SHOW' }))).toContain('no-show');
  });

  it('explains who cancelled', () => {
    expect(describeChange(A(), A({ status: 'CANCELLED', cancelledBy: 'ADMIN' }))).toContain('salon cancelled');
    expect(describeChange(A(), A({ status: 'CANCELLED', cancelledBy: 'SYSTEM' }))).toContain('payment was not completed');
  });

  it('announces a changed time (in salon time), specialist and payment status', () => {
    expect(describeChange(A(), A({ startsAt: '2030-01-08T11:30:00-06:00' }))).toContain('changed your appointment time to');
    expect(describeChange(A(), A({ staffName: 'Specialist Two' }))).toContain('Specialist Two');
    expect(describeChange(A({ paymentMethod: 'ONLINE_CARD' }), A({ paymentMethod: 'ONLINE_CARD', paymentStatus: 'PAID' }))).toContain('Paid online by card');
  });
});
