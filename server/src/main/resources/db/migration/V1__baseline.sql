-- V1: baseline. Extensions + salon_settings. Domain tables arrive in V2+ (Phase 3).
-- btree_gist is required by the appointment overlap exclusion constraint (Phase 4).
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE salon_settings (
    setting_key   VARCHAR(100) PRIMARY KEY,
    setting_value TEXT         NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO salon_settings (setting_key, setting_value) VALUES
    ('salon.name',          'Kahvi Hair Salon Inc.'),
    ('salon.address',       '518 W Boughton Rd, Bolingbrook, Illinois, USA'),
    ('salon.phone',         '+1 (630) 759-3950'),
    ('salon.timezone',      'America/Chicago');
