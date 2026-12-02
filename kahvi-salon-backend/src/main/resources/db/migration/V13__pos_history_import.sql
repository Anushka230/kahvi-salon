-- V13: historical POS data imported from the salon's Excel exports (appointments, call log, service lines).
-- These tables are separate from the live booking tables (customers/appointments/payments) on purpose: the POS
-- history has several services and stylists per appointment, overlapping slots, optional phones and no e-mail,
-- none of which the live booking schema allows. All dates/times are LOCAL salon wall-clock values (no tz shifting),
-- exactly as they appear in the source files. Data is loaded by tools/pos-import/import_pos.py, never by the app.

CREATE TABLE pos_import_batch (
    id         BIGSERIAL PRIMARY KEY,
    source     VARCHAR(40)  NOT NULL,                 -- APPOINTMENTS | CALL_LOG | SERVICES_BY_STYLIST | ...
    file_name  VARCHAR(255) NOT NULL,
    file_sha256 CHAR(64)    NOT NULL UNIQUE,          -- the same file can never be imported twice
    rows_read  INTEGER      NOT NULL,
    rows_loaded INTEGER     NOT NULL,
    rows_skipped INTEGER    NOT NULL,
    notes      VARCHAR(2000),
    imported_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE pos_stylist (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE
);
-- Spelling variants in the exports ("Fabiola Gonzales") that were merged into one stylist.
CREATE TABLE pos_stylist_alias (
    raw_name   VARCHAR(150) PRIMARY KEY,
    stylist_id BIGINT NOT NULL REFERENCES pos_stylist (id)
);

CREATE TABLE pos_customer (
    id           BIGSERIAL PRIMARY KEY,
    customer_key VARCHAR(200) NOT NULL UNIQUE,        -- 'P:<10-digit phone>' or 'N:<UPPER NAME>' when no valid phone
    full_name    VARCHAR(150) NOT NULL,
    phone        VARCHAR(15)                          -- digits only, NULL when the export had none/invalid
);
CREATE INDEX idx_pos_customer_phone ON pos_customer (phone);
CREATE INDEX idx_pos_customer_name  ON pos_customer (lower(full_name));

CREATE TABLE pos_appointment (
    id           BIGINT PRIMARY KEY,                  -- AppointmentId from the POS
    customer_id  BIGINT      NOT NULL REFERENCES pos_customer (id),
    appt_date    DATE        NOT NULL,
    start_time   TIME        NOT NULL,                -- earliest slot
    slot_count   INTEGER     NOT NULL CHECK (slot_count > 0),
    status       VARCHAR(10) NOT NULL CHECK (status IN ('Close', 'Open', 'Progress', 'Cancel')),
    batch_id     BIGINT      NOT NULL REFERENCES pos_import_batch (id)
);
CREATE INDEX idx_pos_appt_date     ON pos_appointment (appt_date);
CREATE INDEX idx_pos_appt_customer ON pos_appointment (customer_id);
CREATE INDEX idx_pos_appt_status   ON pos_appointment (status);

CREATE TABLE pos_appointment_stylist (
    appointment_id BIGINT NOT NULL REFERENCES pos_appointment (id) ON DELETE CASCADE,
    stylist_id     BIGINT NOT NULL REFERENCES pos_stylist (id),
    PRIMARY KEY (appointment_id, stylist_id)
);
CREATE INDEX idx_pos_appt_stylist ON pos_appointment_stylist (stylist_id);

CREATE TABLE pos_appointment_service (
    appointment_id BIGINT       NOT NULL REFERENCES pos_appointment (id) ON DELETE CASCADE,
    service_name   VARCHAR(150) NOT NULL,
    PRIMARY KEY (appointment_id, service_name)
);
CREATE INDEX idx_pos_appt_service ON pos_appointment_service (service_name);

CREATE TABLE pos_appointment_slot (
    appointment_id BIGINT NOT NULL REFERENCES pos_appointment (id) ON DELETE CASCADE,
    slot_time      TIME   NOT NULL,
    PRIMARY KEY (appointment_id, slot_time)
);

-- Rows of the three "services for date" extracts (by stylist / by hour / by customer). They carry the only payment data
-- in the exports and have no appointment id, so they are kept as their own line items rather than linked to appointments.
CREATE TABLE pos_service_line (
    id            BIGSERIAL PRIMARY KEY,
    natural_key   CHAR(64)     NOT NULL UNIQUE,       -- sha256 of the row's values: same line in two files loads once
    source        VARCHAR(40)  NOT NULL,
    start_time    TIME,
    end_time      TIME,
    service_name  VARCHAR(150) NOT NULL,
    stylist_id    BIGINT REFERENCES pos_stylist (id),
    customer_name VARCHAR(150),
    phone         VARCHAR(15),
    is_walkin     BOOLEAN      NOT NULL,
    is_blocked    BOOLEAN      NOT NULL DEFAULT FALSE, -- lunch / salon-closed placeholders, not real customers
    status        VARCHAR(10)  NOT NULL,
    invoice_id    VARCHAR(30),
    pay_type      VARCHAR(30),
    pay_amount    NUMERIC(10, 2) CHECK (pay_amount IS NULL OR pay_amount >= 0),
    tip_amount    NUMERIC(10, 2) CHECK (tip_amount IS NULL OR tip_amount >= 0),
    paid_at       TIMESTAMP,
    created_at_pos TIMESTAMP,
    batch_id      BIGINT       NOT NULL REFERENCES pos_import_batch (id)
);
CREATE INDEX idx_pos_line_stylist ON pos_service_line (stylist_id);
CREATE INDEX idx_pos_line_paid    ON pos_service_line (paid_at);

CREATE TABLE pos_call_log (
    id            BIGSERIAL PRIMARY KEY,
    called_at     TIMESTAMP    NOT NULL,
    line          VARCHAR(5)   NOT NULL,
    phone         VARCHAR(15),                        -- digits only; NULL for PRIVATE / OUT-OF-AREA / unreadable numbers
    phone_label   VARCHAR(30),                        -- the original text when there is no usable number (e.g. PRIVATE)
    caller_name   VARCHAR(150),                       -- caller-ID name; NULL when "Not Available"
    pos_customer_ref INTEGER,                         -- CustomerId inside the legacy POS (NULL = unknown caller)
    total_visits  INTEGER,
    last_visit    TIMESTAMP,                          -- NULL when the POS had the 1899 "never" placeholder
    first_name    VARCHAR(100),
    last_name     VARCHAR(100),
    batch_id      BIGINT       NOT NULL REFERENCES pos_import_batch (id),
    CHECK (phone IS NOT NULL OR phone_label IS NOT NULL)
);
CREATE UNIQUE INDEX uq_pos_call ON pos_call_log (called_at, (coalesce(phone, phone_label)), line);
CREATE INDEX idx_pos_call_time  ON pos_call_log (called_at);
CREATE INDEX idx_pos_call_phone ON pos_call_log (phone);
