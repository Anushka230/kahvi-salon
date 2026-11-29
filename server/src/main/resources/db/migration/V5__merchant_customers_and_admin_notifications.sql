-- V5: merchant features. Customer notes + the admin notification feed (new bookings).
ALTER TABLE customers ADD COLUMN notes VARCHAR(2000);

CREATE TABLE admin_notifications (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type             VARCHAR(30)  NOT NULL,
    message          VARCHAR(500) NOT NULL,
    appointment_id   UUID REFERENCES appointments (id) ON DELETE SET NULL,
    reference_number VARCHAR(20),
    is_read          BOOLEAN      NOT NULL DEFAULT FALSE,
    dedupe_key       VARCHAR(150) NOT NULL UNIQUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_admin_notifications_created ON admin_notifications (created_at DESC);

INSERT INTO salon_settings (setting_key, setting_value) VALUES
    ('notify.admin.enabled', 'true'),
    ('notify.admin.phone',   '');
