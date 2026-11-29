-- Starting prices in US dollars requested by the owner. Converted from the reference menu (rupees) at about 85 INR per USD,
-- rounded to whole dollars, with a $5 floor for threading. They are PLACEHOLDERS: set the real prices in Merchant portal -> Services.
-- Only services that still have no price are filled in, so prices the owner already set are never overwritten.
UPDATE services s SET price = v.price
FROM (VALUES
    ('Classic Facial', 14.00), ('Gold Facial', 21.00), ('Fruit Facial', 12.00),
    ('Hair Cut', 7.00), ('Hair Spa', 18.00), ('Hair Coloring (Global)', 41.00),
    ('Gel Manicure', 12.00), ('Basic Manicure', 7.00), ('Pedicure', 9.00),
    ('Full Body Massage', 29.00), ('Head Massage', 7.00), ('Back & Shoulder Massage', 14.00),
    ('Bridal Makeup', 141.00), ('Party Makeup', 41.00), ('Engagement Makeup', 94.00),
    ('Eyebrow Threading', 5.00), ('Upper Lip Threading', 5.00), ('Full Face Threading', 10.00),
    ('Waxing (Full Arms)', 6.00), ('Waxing (Full Legs)', 9.00), ('Full Body Waxing', 29.00)
) AS v(name, price)
WHERE s.name = v.name AND s.price IS NULL AND s.active = TRUE;
