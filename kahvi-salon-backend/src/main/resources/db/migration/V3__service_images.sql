-- V3: starter photos for the seeded services (free-to-use Pexels stock photos, see
-- kahvi-salon-frontend/public/images/services/CREDITS.md). They are served by the frontend as static files.
-- Only fills services that have no image yet, so photos uploaded by the owner are never overwritten.
UPDATE services s SET image_url = v.url
FROM (VALUES
    ('Women''s Haircut',         '/images/services/womens-haircut.jpg'),
    ('Men''s Haircut',           '/images/services/mens-haircut.jpg'),
    ('Children''s Haircut',      '/images/services/childrens-haircut.jpg'),
    ('Full Hair Color',          '/images/services/full-hair-color.jpg'),
    ('Root Touch-up',            '/images/services/root-touch-up.jpg'),
    ('Highlights',               '/images/services/highlights.jpg'),
    ('Balayage',                 '/images/services/balayage.jpg'),
    ('Keratin Treatment',        '/images/services/keratin-treatment.jpg'),
    ('Hair Straightening',       '/images/services/hair-straightening.jpg'),
    ('Perm',                     '/images/services/perm.jpg'),
    ('Hair Extensions',          '/images/services/hair-extensions.jpg'),
    ('Blowout',                  '/images/services/blowout.jpg'),
    ('Hair Styling',             '/images/services/hair-styling.jpg'),
    ('Special Occasion Styling', '/images/services/special-occasion-styling.jpg')
) AS v(name, url)
WHERE s.name = v.name AND s.image_url IS NULL;
