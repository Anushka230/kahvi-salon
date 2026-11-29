-- V4: customer reviews (managed by the owner; nothing is pre-filled) + sample gallery photos.
CREATE TABLE reviews (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_name VARCHAR(100)  NOT NULL,
    rating      INTEGER       NOT NULL CHECK (rating BETWEEN 1 AND 5),
    review_text VARCHAR(1500) NOT NULL,
    source      VARCHAR(60),                      -- e.g. Google, Facebook, In person
    published   BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_reviews_published ON reviews (published, created_at DESC);

-- Sample (stock) photos so the gallery is not empty. Only inserted when the gallery has no photos yet.
-- Credits: kahvi-salon-frontend/public/images/gallery/CREDITS.md. Replace with the salon's own work in the admin.
INSERT INTO gallery_photos (category, title, image_url, sort_order)
SELECT v.category, v.title, v.url, v.ord
FROM (VALUES
    ('HAIRCUTS',             'Precision cut',          '/images/gallery/haircut-precision.jpg',        1),
    ('HAIRCUTS',             'Short cut',              '/images/gallery/haircut-short.jpg',            2),
    ('HAIRCUTS',             'Barbershop cut',         '/images/gallery/haircut-barbershop.jpg',       3),
    ('HAIR_COLORING',        'Color application',      '/images/gallery/color-application.jpg',        4),
    ('HAIR_COLORING',        'Copper red color',       '/images/gallery/color-red.jpg',                5),
    ('HIGHLIGHTS',           'Foil highlights',        '/images/gallery/highlights-foil.jpg',          6),
    ('HIGHLIGHTS',           'Blonde highlights',      '/images/gallery/highlights-blonde.jpg',        7),
    ('BALAYAGE',             'Hand-painted balayage',  '/images/gallery/balayage-brush.jpg',           8),
    ('BALAYAGE',             'Long blonde balayage',   '/images/gallery/balayage-long.jpg',            9),
    ('HAIR_TRANSFORMATIONS', 'Bold red bob',           '/images/gallery/transformation-red-bob.jpg',  10),
    ('HAIR_TRANSFORMATIONS', 'Soft caramel waves',     '/images/gallery/transformation-waves.jpg',    11),
    ('STYLING',              'Curls',                  '/images/gallery/styling-curls.jpg',           12),
    ('STYLING',              'Bridal updo',            '/images/gallery/styling-updo.jpg',            13),
    ('STYLING',              'Floral updo',            '/images/gallery/styling-flowers.jpg',         14)
) AS v(category, title, url, ord)
WHERE NOT EXISTS (SELECT 1 FROM gallery_photos);
