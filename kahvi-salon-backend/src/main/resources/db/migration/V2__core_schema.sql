-- V2: core domain schema. All business times are LOCAL (America/Chicago) TIME/DATE values;
-- all instants (appointments, logs) are timestamptz stored in UTC.

CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(150) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'STAFF')),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE TABLE customers (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name        VARCHAR(150) NOT NULL,
    email            VARCHAR(255) NOT NULL,
    phone            VARCHAR(20)  NOT NULL,            -- normalized E.164
    sms_consent      BOOLEAN      NOT NULL DEFAULT FALSE,
    sms_consent_at   TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_customers_phone ON customers (phone);
CREATE INDEX idx_customers_name ON customers (lower(full_name));

CREATE TABLE service_categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    sort_order  INTEGER      NOT NULL DEFAULT 0
);

CREATE TABLE services (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category_id      UUID         NOT NULL REFERENCES service_categories (id),
    name             VARCHAR(150) NOT NULL UNIQUE,
    description      VARCHAR(1000),
    price            NUMERIC(10, 2) CHECK (price IS NULL OR price >= 0),   -- NULL = "Contact salon for pricing"
    duration_minutes INTEGER      NOT NULL CHECK (duration_minutes BETWEEN 5 AND 720),
    image_url        VARCHAR(500),
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order       INTEGER      NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_services_category ON services (category_id);

CREATE TABLE staff (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name      VARCHAR(150) NOT NULL,
    specialization VARCHAR(255),
    photo_url      VARCHAR(500),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE business_hours (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    day_of_week INTEGER NOT NULL UNIQUE CHECK (day_of_week BETWEEN 1 AND 7),  -- ISO: 1=Monday
    open_time   TIME,
    close_time  TIME,
    closed      BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (closed OR (open_time IS NOT NULL AND close_time IS NOT NULL AND open_time < close_time))
);

CREATE TABLE staff_availability (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    staff_id    UUID    NOT NULL REFERENCES staff (id) ON DELETE CASCADE,
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time  TIME    NOT NULL,
    end_time    TIME    NOT NULL,
    CHECK (start_time < end_time),
    UNIQUE (staff_id, day_of_week)
);

CREATE TABLE staff_breaks (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    staff_id    UUID    NOT NULL REFERENCES staff (id) ON DELETE CASCADE,
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time  TIME    NOT NULL,
    end_time    TIME    NOT NULL,
    label       VARCHAR(100),
    CHECK (start_time < end_time)
);
CREATE INDEX idx_staff_breaks_staff ON staff_breaks (staff_id);

CREATE TABLE holidays (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    holiday_date DATE         NOT NULL UNIQUE,
    name         VARCHAR(150) NOT NULL
);

CREATE TABLE appointments (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference_number VARCHAR(20)  NOT NULL UNIQUE,
    customer_id      UUID         NOT NULL REFERENCES customers (id),
    service_id       UUID         NOT NULL REFERENCES services (id),
    staff_id         UUID         NOT NULL REFERENCES staff (id),
    start_at         TIMESTAMPTZ  NOT NULL,
    end_at           TIMESTAMPTZ  NOT NULL,
    blocked_until    TIMESTAMPTZ  NOT NULL,            -- end_at + buffer; the stylist is unavailable until then
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING','CONFIRMED','COMPLETED','CANCELLED','NO_SHOW')),
    price_snapshot   NUMERIC(10, 2),                   -- service price at booking time (NULL = unpriced)
    duration_minutes INTEGER      NOT NULL,
    special_requests VARCHAR(1000),
    sms_consent      BOOLEAN      NOT NULL DEFAULT FALSE,
    cancel_reason    VARCHAR(500),
    cancelled_at     TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (start_at < end_at AND end_at <= blocked_until)
);
CREATE INDEX idx_appointments_start    ON appointments (start_at);
CREATE INDEX idx_appointments_status   ON appointments (status);
CREATE INDEX idx_appointments_customer ON appointments (customer_id);
CREATE INDEX idx_appointments_staff    ON appointments (staff_id, start_at);

-- Database-level double-booking guard: no two ACTIVE appointments may overlap for one stylist.
-- This is the final backstop even if application locking is bypassed.
ALTER TABLE appointments ADD CONSTRAINT appointments_no_overlap
    EXCLUDE USING gist (staff_id WITH =, tstzrange(start_at, blocked_until, '[)') WITH &&)
    WHERE (status IN ('PENDING', 'CONFIRMED'));

CREATE TABLE payments (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID          NOT NULL REFERENCES appointments (id),
    amount         NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    method         VARCHAR(30)   NOT NULL DEFAULT 'IN_STORE',
    recorded_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    recorded_by    VARCHAR(255)
);
CREATE INDEX idx_payments_appointment ON payments (appointment_id);

CREATE TABLE sms_logs (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id     UUID REFERENCES appointments (id) ON DELETE SET NULL,
    recipient          VARCHAR(20)  NOT NULL,
    message_type       VARCHAR(30)  NOT NULL,
    body               VARCHAR(1000) NOT NULL,
    status             VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING','SENT','FAILED','SKIPPED')),
    provider           VARCHAR(20),
    provider_reference VARCHAR(100),
    error_details      VARCHAR(1000),
    attempts           INTEGER      NOT NULL DEFAULT 0,
    next_retry_at      TIMESTAMPTZ,
    dedupe_key         VARCHAR(150) NOT NULL UNIQUE,   -- prevents duplicate notifications
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at            TIMESTAMPTZ
);
CREATE INDEX idx_sms_logs_retry ON sms_logs (status, next_retry_at);
CREATE INDEX idx_sms_logs_appointment ON sms_logs (appointment_id);

CREATE TABLE gallery_photos (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category   VARCHAR(30)  NOT NULL CHECK (category IN
               ('HAIRCUTS','HAIR_COLORING','HIGHLIGHTS','BALAYAGE','HAIR_TRANSFORMATIONS','STYLING')),
    title      VARCHAR(150),
    image_url  VARCHAR(500) NOT NULL,
    sort_order INTEGER      NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE contact_messages (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(150)  NOT NULL,
    email      VARCHAR(255)  NOT NULL,
    phone      VARCHAR(30),
    message    VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    handled    BOOLEAN       NOT NULL DEFAULT FALSE
);

-- ---------------------------------------------------------------- seed data
-- Opening hours are PROVISIONAL (flag hours.verified=false) until the owner confirms them.
INSERT INTO business_hours (day_of_week, open_time, close_time, closed) VALUES
    (1, '10:00', '20:00', FALSE),
    (2, '10:00', '20:00', FALSE),
    (3, NULL,    NULL,    TRUE),
    (4, '10:00', '20:00', FALSE),
    (5, '10:00', '20:00', FALSE),
    (6, '09:00', '17:00', FALSE),
    (7, NULL,    NULL,    TRUE);

INSERT INTO salon_settings (setting_key, setting_value) VALUES
    ('hours.verified',               'false'),
    ('booking.max_advance_days',     '60'),
    ('booking.min_notice_hours',     '2'),
    ('booking.buffer_minutes',       '10'),
    ('booking.slot_interval_minutes','15'),
    ('cancellation.min_hours_before','24'),
    ('cancellation.policy_text',     'Please cancel at least 24 hours before your appointment.'),
    ('sms.enabled',                  'true'),
    ('sms.reminder_hours',           '24'),
    ('contact.email',                '');

INSERT INTO service_categories (name, description, sort_order) VALUES
    ('Haircuts',        'Cuts for women, men and children.',            1),
    ('Hair Coloring',   'Color, touch-ups, highlights and balayage.',   2),
    ('Hair Treatments', 'Smoothing, straightening, perms and extensions.', 3),
    ('Hair Styling',    'Blowouts and everyday or event styling.',      4);

-- Prices intentionally NULL ("Contact salon for pricing"); durations are editable starting defaults.
INSERT INTO services (category_id, name, description, price, duration_minutes, sort_order)
SELECT c.id, v.name, v.descr, NULL, v.dur, v.ord
FROM (VALUES
    ('Haircuts',        'Women''s Haircut',         'A cut tailored to your hair type and style.',               60, 1),
    ('Haircuts',        'Men''s Haircut',           'A clean, precise cut and finish.',                          30, 2),
    ('Haircuts',        'Children''s Haircut',      'A relaxed, friendly cut for younger clients.',              30, 3),
    ('Hair Coloring',   'Full Hair Color',          'All-over color from roots to ends.',                       120, 1),
    ('Hair Coloring',   'Root Touch-up',            'Refresh color at the roots between full services.',         90, 2),
    ('Hair Coloring',   'Highlights',               'Lighter dimensions woven through the hair.',               150, 3),
    ('Hair Coloring',   'Balayage',                 'Hand-painted, natural-looking color.',                     180, 4),
    ('Hair Treatments', 'Keratin Treatment',        'A smoothing treatment to reduce frizz.',                   180, 1),
    ('Hair Treatments', 'Hair Straightening',       'Straightening service for a sleek finish.',                180, 2),
    ('Hair Treatments', 'Perm',                     'Add curl or wave that lasts.',                             150, 3),
    ('Hair Treatments', 'Hair Extensions',          'Add length or volume with extensions.',                    120, 4),
    ('Hair Styling',    'Blowout',                  'Wash and professional blow-dry styling.',                   45, 1),
    ('Hair Styling',    'Hair Styling',             'Styling for everyday or a night out.',                      60, 2),
    ('Hair Styling',    'Special Occasion Styling', 'Event styling for weddings, parties and celebrations.',     90, 3)
) AS v(cat, name, descr, dur, ord)
JOIN service_categories c ON c.name = v.cat;
