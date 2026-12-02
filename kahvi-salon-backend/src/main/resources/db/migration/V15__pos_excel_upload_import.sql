-- V15: in-app Excel upload (preview -> confirm). Extends the existing import history; nothing is removed or rewritten.

ALTER TABLE pos_import_batch
    ADD COLUMN status         VARCHAR(20)  NOT NULL DEFAULT 'IMPORTED',   -- existing rows were all committed imports
    ADD COLUMN rows_duplicate INTEGER      NOT NULL DEFAULT 0,            -- already in the database / repeated inside the file
    ADD COLUMN rows_failed    INTEGER      NOT NULL DEFAULT 0,            -- rows that could not be read (bad id, date, status ...)
    ADD COLUMN imported_by    VARCHAR(255),
    ADD COLUMN via            VARCHAR(10)  NOT NULL DEFAULT 'CLI';        -- CLI script or UPLOAD (merchant dashboard)

-- An uploaded file waits here (admin-only) until it is confirmed or cancelled; the bytes are deleted afterwards.
CREATE TABLE pos_import_job (
    id           UUID PRIMARY KEY,
    source       VARCHAR(40)  NOT NULL,                  -- APPOINTMENTS | CALL_LOG | SERVICES_BY_STYLIST | SERVICES_BY_HOUR | SERVICES_BY_CUSTOMER
    file_name    VARCHAR(255) NOT NULL,
    file_sha256  CHAR(64)     NOT NULL,
    file_size    BIGINT       NOT NULL,
    status       VARCHAR(20)  NOT NULL,                  -- PREVIEWED | IMPORTED | CANCELLED | FAILED
    preview      TEXT         NOT NULL,                  -- JSON summary shown to the admin
    file_data    BYTEA,                                  -- NULL once imported / cancelled / failed
    uploaded_by  VARCHAR(255) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at  TIMESTAMPTZ,
    error        VARCHAR(500),
    batch_id     BIGINT REFERENCES pos_import_batch (id)
);
CREATE INDEX idx_pos_import_job_status ON pos_import_job (status, created_at);
