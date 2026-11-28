-- V6: payment method/status on appointments, who cancelled, and provider references on payments.
ALTER TABLE appointments
    ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT 'PAY_AT_SALON' CHECK (payment_method IN ('PAY_AT_SALON', 'ONLINE_CARD')),
    ADD COLUMN payment_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID' CHECK (payment_status IN ('UNPAID', 'PAID', 'REFUND_DUE', 'REFUNDED')),
    ADD COLUMN cancelled_by   VARCHAR(20) CHECK (cancelled_by IN ('CUSTOMER', 'ADMIN', 'SYSTEM')),
    ADD COLUMN checkout_session_id VARCHAR(255);

ALTER TABLE payments
    ADD COLUMN provider_reference VARCHAR(255),
    ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    ADD COLUMN refunded_at TIMESTAMPTZ;

-- A provider session/charge can be recorded only once (webhook retries are safe).
CREATE UNIQUE INDEX uq_payments_provider_ref ON payments (provider_reference) WHERE provider_reference IS NOT NULL;
CREATE INDEX idx_appointments_stale_holds ON appointments (created_at) WHERE status = 'PENDING' AND payment_method = 'ONLINE_CARD' AND payment_status = 'UNPAID';

-- Appointments that already have a recorded payment are PAID.
UPDATE appointments a SET payment_status = 'PAID' WHERE EXISTS (SELECT 1 FROM payments p WHERE p.appointment_id = a.id);
