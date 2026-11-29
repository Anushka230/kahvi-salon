-- In-app notifications for customers (booking received / confirmed / changed / cancelled / reminder).
-- They are created whether or not the customer opted in to SMS, so every customer sees them in their account.
CREATE TABLE customer_notifications (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID         NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    type           VARCHAR(30)  NOT NULL,
    message        VARCHAR(600) NOT NULL,
    dedupe_key     VARCHAR(200) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_customer_notifications_dedupe UNIQUE (dedupe_key)
);
CREATE INDEX idx_customer_notifications_appt ON customer_notifications (appointment_id, created_at DESC);

-- Reminder goes out 5 hours before the appointment (editable by the owner in Settings).
UPDATE salon_settings SET setting_value = '5' WHERE setting_key = 'sms.reminder_hours' AND setting_value = '24';
