-- Invented past visits and stars between the invented people of demo-data.mjs. Can be run again without doubling them.
-- The visit of 050-9000017 is left without stars, to try rating from both sides.
CREATE TEMP TABLE demo_stars (phone text, nr int, by_client int, by_cleaner int);
INSERT INTO demo_stars VALUES
('+972509000011', 1, 5, 5), ('+972509000011', 2, 5, 4), ('+972509000011', 3, 4, 5),
('+972509000012', 1, 4, 5), ('+972509000012', 2, 4, 5),
('+972509000013', 1, 5, 5), ('+972509000013', 2, 5, 5),
('+972509000014', 1, 3, 4), ('+972509000014', 2, 4, 5), ('+972509000014', 3, 4, 5),
('+972509000015', 1, 5, 5), ('+972509000015', 2, 4, 4),
('+972509000016', 1, 5, 5),
('+972509000017', 1, NULL, NULL),
('+972509000018', 1, 5, 5), ('+972509000018', 2, 5, 5), ('+972509000018', 3, 4, 5),
('+972509000019', 1, 4, 5), ('+972509000019', 2, 5, 4),
('+972509000020', 1, 4, 5), ('+972509000020', 2, 3, 4),
('+972509000021', 1, 5, 5), ('+972509000021', 2, 5, 5);

CREATE TEMP TABLE demo_visit AS
SELECT md5('demo-visit ' || s.phone || s.nr)::uuid AS id, dana.id AS client_id, u.id AS cleaner_id, c.city_code, c.price_per_hour, c.transport_price,
       current_date - (s.nr * 14 + right(s.phone, 2)::int % 7) AS day, s.by_client, s.by_cleaner
FROM demo_stars s
JOIN app_user u ON u.phone = s.phone
JOIN app_user dana ON dana.phone = '+972509000001'
JOIN LATERAL (SELECT * FROM cleaner_city WHERE user_id = u.id ORDER BY transport_price, city_code LIMIT 1) c ON true;

INSERT INTO booking (id, client_id, cleaner_id, city_code, address, start_date, start_time, duration_minutes, frequency, note,
                     price_per_hour, transport_price, status, created_at, updated_at, accepted_at, version)
SELECT id, client_id, cleaner_id, city_code, 'רחוב הדוגמה 1', day, '09:00', 180, 'ONE_TIME', '',
       price_per_hour, transport_price, 'ACCEPTED', day - 5, day - 4, day - 4, 0
FROM demo_visit ON CONFLICT DO NOTHING;

INSERT INTO rating (id, booking_id, author_id, subject_id, stars, updated_at)
SELECT md5('demo-client ' || id)::uuid, id, client_id, cleaner_id, by_client, now() FROM demo_visit WHERE by_client IS NOT NULL
UNION ALL
SELECT md5('demo-cleaner ' || id)::uuid, id, cleaner_id, client_id, by_cleaner, now() FROM demo_visit WHERE by_cleaner IS NOT NULL
ON CONFLICT DO NOTHING;
