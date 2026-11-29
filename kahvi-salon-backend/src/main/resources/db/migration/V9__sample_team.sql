-- Sample team requested by the owner (names/roles/photos are placeholders: edit or replace them in Merchant portal -> Staff).
-- Photos are stock portraits in the frontend's /images/team folder (see CREDITS.md there).
UPDATE staff SET active = FALSE WHERE full_name LIKE 'Placeholder Stylist%';

WITH new_staff AS (
    INSERT INTO staff (full_name, specialization, photo_url, active)
    SELECT v.full_name, v.specialization, v.photo_url, TRUE
    FROM (VALUES
        ('Aisha Khan',     'Senior Hair Specialist',        '/images/team/aisha.jpg'),
        ('Maya Johnson',   'Facial & Skin Care Specialist', '/images/team/maya.jpg'),
        ('Sofia Martinez', 'Nail Technician',               '/images/team/sofia.jpg'),
        ('Daniel Brooks',  'Massage Therapist',             '/images/team/daniel.jpg'),
        ('Priya Patel',    'Makeup Artist',                 '/images/team/priya.jpg')
    ) AS v(full_name, specialization, photo_url)
    WHERE NOT EXISTS (SELECT 1 FROM staff s WHERE s.full_name = v.full_name)
    RETURNING id
),
hours AS (
    INSERT INTO staff_availability (staff_id, day_of_week, start_time, end_time)
    SELECT n.id, d.day, CASE WHEN d.day = 6 THEN TIME '09:00' ELSE TIME '10:00' END, CASE WHEN d.day = 6 THEN TIME '17:00' ELSE TIME '20:00' END
    FROM new_staff n CROSS JOIN (VALUES (1), (2), (4), (5), (6)) AS d(day)
    RETURNING 1
)
INSERT INTO staff_breaks (staff_id, day_of_week, start_time, end_time, label)
SELECT n.id, d.day, TIME '13:00', TIME '14:00', 'Lunch'
FROM new_staff n CROSS JOIN (VALUES (1), (2), (4), (5)) AS d(day);
