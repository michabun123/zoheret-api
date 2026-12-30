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

-- A crowd of invented clients (050-9000040 and up, nobody can sign in as them), so that the ladies have different numbers of ratings
CREATE TEMP TABLE demo_crowd (phone text, five int, four int, three int, two int, one int);
INSERT INTO demo_crowd VALUES
('+972509000011', 26, 7, 1, 0, 0), ('+972509000012', 5, 4, 1, 0, 0), ('+972509000013', 19, 2, 0, 0, 0),
('+972509000014', 1, 2, 1, 1, 0),  ('+972509000015', 8, 4, 1, 0, 0), ('+972509000016', 3, 1, 0, 0, 0),
('+972509000017', 23, 6, 1, 1, 0), ('+972509000018', 17, 5, 1, 0, 0), ('+972509000019', 4, 2, 1, 0, 0),
('+972509000020', 1, 1, 1, 0, 1),  ('+972509000021', 14, 2, 0, 0, 0), ('+972509000022', 2, 1, 0, 0, 0);

INSERT INTO app_user (id, role, name, phone, whatsapp, password_hash, ui_language, created_at, tokens_valid_from)
SELECT md5('demo-crowd ' || n)::uuid, 'CLIENT', 'לקוחה ' || n, '+9725090000' || (39 + n), '+9725090000' || (39 + n), 'no sign-in', 'HE', now(), now()
FROM generate_series(1, 34) n ON CONFLICT DO NOTHING;

CREATE TEMP TABLE demo_crowd_visit AS
SELECT md5('demo-crowd-visit ' || s.phone || n)::uuid AS id, client.id AS client_id, u.id AS cleaner_id, c.city_code, c.price_per_hour, c.transport_price,
       current_date - (60 + n * 3) AS day, 4 + n % 2 AS by_cleaner,
       CASE WHEN n <= five THEN 5 WHEN n <= five + four THEN 4 WHEN n <= five + four + three THEN 3 WHEN n <= five + four + three + two THEN 2 ELSE 1 END AS by_client
FROM demo_crowd s
JOIN app_user u ON u.phone = s.phone
JOIN LATERAL generate_series(1, five + four + three + two + one) n ON true
JOIN app_user client ON client.phone = '+9725090000' || (39 + n)
JOIN LATERAL (SELECT * FROM cleaner_city WHERE user_id = u.id ORDER BY transport_price, city_code LIMIT 1) c ON true;

INSERT INTO booking (id, client_id, cleaner_id, city_code, address, start_date, start_time, duration_minutes, frequency, note,
                     price_per_hour, transport_price, status, created_at, updated_at, accepted_at, version)
SELECT id, client_id, cleaner_id, city_code, 'רחוב הדוגמה 1', day, '09:00', 180, 'ONE_TIME', '',
       price_per_hour, transport_price, 'ACCEPTED', day - 5, day - 4, day - 4, 0
FROM demo_crowd_visit ON CONFLICT DO NOTHING;

INSERT INTO rating (id, booking_id, author_id, subject_id, stars, updated_at)
SELECT md5('demo-client ' || id)::uuid, id, client_id, cleaner_id, by_client, now() FROM demo_crowd_visit
UNION ALL
SELECT md5('demo-cleaner ' || id)::uuid, id, cleaner_id, client_id, by_cleaner, now() FROM demo_crowd_visit
ON CONFLICT DO NOTHING;
