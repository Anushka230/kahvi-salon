-- V7: the salon is a BEAUTY salon. Switch the service menu to facial / hair / nails / massage / makeup / threading / waxing
-- (names, descriptions and durations follow the reference project https://github.com/kavyanerella65/beauty-parlour-appointment-system, MIT).
-- Prices are intentionally NULL ("Contact salon for pricing"): the reference prices are in another currency. Durations are editable.

-- 1) Old hair-only menu: delete services nobody has booked; HIDE the ones with appointments so booking history stays intact.
DELETE FROM services WHERE id NOT IN (SELECT service_id FROM appointments);
UPDATE services SET active = FALSE;
DELETE FROM service_categories WHERE id NOT IN (SELECT category_id FROM services);
UPDATE service_categories SET sort_order = sort_order + 100;   -- any leftover old category sorts after the new ones

-- 2) New categories
INSERT INTO service_categories (name, description, sort_order) VALUES
    ('Facial',    'Facials for fresh, glowing skin.',          1),
    ('Hair',      'Cuts, spa treatments and color.',           2),
    ('Nails',     'Manicures and pedicures.',                  3),
    ('Massage',   'Relaxing massage to release tension.',      4),
    ('Makeup',    'Bridal, engagement and party makeup.',      5),
    ('Threading', 'Precise threading for brows and face.',     6),
    ('Waxing',    'Smooth, long-lasting hair removal.',        7);

-- 3) New services
INSERT INTO services (category_id, name, description, price, duration_minutes, image_url, sort_order)
SELECT c.id, v.name, v.descr, NULL, v.dur, v.img, v.ord
FROM (VALUES
    ('Facial',    'Classic Facial',            'Deep cleansing facial for glowing skin.',                      60,  '/images/services/classic-facial.jpg',          1),
    ('Facial',    'Gold Facial',               'Gold-infused facial for bright and smooth skin.',              75,  '/images/services/gold-facial.jpg',             2),
    ('Facial',    'Fruit Facial',              'Natural fruit-based treatment for a fresh glow.',              50,  '/images/services/fruit-facial.jpg',            3),
    ('Hair',      'Hair Cut',                  'Trendy haircut by a professional stylist.',                    45,  '/images/services/hair-cut.jpg',                1),
    ('Hair',      'Hair Spa',                  'Deep conditioning treatment for damaged hair.',                60,  '/images/services/hair-spa.jpg',                2),
    ('Hair',      'Hair Coloring (Global)',    'Full hair color with premium products.',                      120,  '/images/services/hair-coloring.jpg',           3),
    ('Nails',     'Gel Manicure',              'Long-lasting gel polish with nail shaping.',                   50,  '/images/services/gel-manicure.jpg',            1),
    ('Nails',     'Basic Manicure',            'Cut, file and polish for neat hands.',                         40,  '/images/services/basic-manicure.jpg',          2),
    ('Nails',     'Pedicure',                  'Relaxing foot care treatment.',                                50,  '/images/services/pedicure.jpg',                3),
    ('Massage',   'Full Body Massage',         'Relaxing massage to relieve stress.',                          90,  '/images/services/full-body-massage.jpg',       1),
    ('Massage',   'Head Massage',              'Oil-based head massage for relaxation.',                       30,  '/images/services/head-massage.jpg',            2),
    ('Massage',   'Back & Shoulder Massage',   'Relieves back and neck tension.',                              45,  '/images/services/back-shoulder-massage.jpg',   3),
    ('Makeup',    'Bridal Makeup',             'Complete bridal makeup with hairstyling.',                    180,  '/images/services/bridal-makeup.jpg',           1),
    ('Makeup',    'Party Makeup',              'Glam look for parties and events.',                            90,  '/images/services/party-makeup.jpg',            2),
    ('Makeup',    'Engagement Makeup',         'Elegant look for an engagement ceremony.',                    150,  '/images/services/engagement-makeup.jpg',       3),
    ('Threading', 'Eyebrow Threading',         'Perfect eyebrow shaping.',                                     10,  '/images/services/eyebrow-threading.jpg',       1),
    ('Threading', 'Upper Lip Threading',       'Quick upper lip hair removal.',                                 5,  '/images/services/upper-lip-threading.jpg',     2),
    ('Threading', 'Full Face Threading',       'Complete facial hair removal.',                                20,  '/images/services/full-face-threading.jpg',     3),
    ('Waxing',    'Waxing (Full Arms)',        'Smooth and soft arms waxing.',                                 30,  '/images/services/waxing-full-arms.jpg',        1),
    ('Waxing',    'Waxing (Full Legs)',        'Complete leg waxing service.',                                 45,  '/images/services/waxing-full-legs.jpg',        2),
    ('Waxing',    'Full Body Waxing',          'Complete body waxing for smooth skin.',                       120,  '/images/services/full-body-waxing.jpg',        3)
) AS v(cat, name, descr, dur, img, ord)
JOIN service_categories c ON c.name = v.cat;

-- 4) Gallery: allow beauty categories and add sample photos for them (the hair samples stay)
ALTER TABLE gallery_photos DROP CONSTRAINT IF EXISTS gallery_photos_category_check;
ALTER TABLE gallery_photos ADD CONSTRAINT gallery_photos_category_check CHECK (category IN
    ('HAIRCUTS','HAIR_COLORING','HIGHLIGHTS','BALAYAGE','HAIR_TRANSFORMATIONS','STYLING',
     'FACIALS','NAILS','MAKEUP','MASSAGE','THREADING_WAXING'));

INSERT INTO gallery_photos (category, title, image_url, sort_order)
SELECT v.category, v.title, v.url, v.ord
FROM (VALUES
    ('FACIALS',          'Classic facial',        '/images/gallery/facial-classic.jpg',     20),
    ('FACIALS',          'Gold facial',           '/images/gallery/facial-gold.jpg',        21),
    ('FACIALS',          'Fruit facial',          '/images/gallery/facial-fruit.jpg',       22),
    ('NAILS',            'Gel manicure',          '/images/gallery/nails-gel.jpg',          23),
    ('NAILS',            'Classic manicure',      '/images/gallery/nails-manicure.jpg',     24),
    ('NAILS',            'Pedicure',              '/images/gallery/nails-pedicure.jpg',     25),
    ('MAKEUP',           'Bridal makeup',         '/images/gallery/makeup-bridal.jpg',      26),
    ('MAKEUP',           'Party makeup',          '/images/gallery/makeup-party.jpg',       27),
    ('MAKEUP',           'Engagement makeup',     '/images/gallery/makeup-engagement.jpg',  28),
    ('MASSAGE',          'Back & shoulder massage','/images/gallery/massage-back.jpg',      29),
    ('MASSAGE',          'Head massage',          '/images/gallery/massage-head.jpg',       30),
    ('THREADING_WAXING', 'Eyebrow threading',     '/images/gallery/threading-eyebrow.jpg',  31),
    ('THREADING_WAXING', 'Arm waxing',            '/images/gallery/waxing-arms.jpg',        32)
) AS v(category, title, url, ord)
WHERE NOT EXISTS (SELECT 1 FROM gallery_photos g WHERE g.image_url = v.url);
