# zoheret-api

## Overview

Backend of **להזמין ניקיון / Order a Clean**, which connects independent cleaning ladies with clients. A cleaning lady registers with her languages, cities, price per hour and travel fee for each city, contact preferences and calendar. A client searches by city, time and frequency and sends a request. She gets a notification; when she agrees, both sides see each other's name and phone, and she sees the address on Google Maps.

`zoheret` is the internal project name: it stays in folders, packages, the database and image names.

## Tech stack

Java 21 · Spring Boot 3.5 (Web, Security, Data JPA, Validation, Actuator) · PostgreSQL 16 · Flyway · Web Push (VAPID) · springdoc-openapi · JUnit 5, Testcontainers · Docker · Kubernetes. Lombok is used for entity getters and setters only.

## Project structure

```
src/main/java/com/mnjlabs/zoheret
  config/       security, rate limiting, typed settings
  controller/   thin REST controllers
  service/      business rules
  repository/   Spring Data repositories
  domain/       entities, plus VisitSeries: the date rules of repeating visits
  dto/          request and response records
  exception/    error codes and the single error handler
src/main/resources/db/migration   Flyway schema and city list
scripts/demo-data.mjs             invented people for a local server
scripts/demo-ratings.sql          past visits and stars between them
k8s/                              Kubernetes manifests
```

## Architecture

```
zoheret-web ──/api──> controllers ─> services ─> repositories ─> PostgreSQL
                                        └─ after commit ─> PushSender ─> Google / Apple / Mozilla push ─> phone
```

- **Privacy lives in one place.** `BookingService.toResponse` decides who sees what. Until she agrees, the client's name, phone and address are not in the response at all. The address is optional in a request and a must once she agrees: until the client gives it, the booking says `addressNeeded`. Both sides see each other's phone and WhatsApp as soon as she agrees. Cancelling hides them again. Search never contains phones.
- **No double booking.** Accepting locks her profile row, then checks for conflicts, so two simultaneous answers cannot both succeed.
- **Repeating visits** are stored as one row (start + frequency), not as many dates. "Monthly" means every 4 weeks, so the weekday stays the same.
- **Search** narrows by city in SQL and checks the calendar in Java, using the same rules as booking. This suits hundreds of cleaning ladies per city; beyond that, move the checks into SQL.
- **A day off** is checked against the first visit of a request only, not later repetitions.
- **Prices are copied** into the request when it is sent, so later changes do not affect it.
- **Notifications** are saved in the same transaction as the change. The push follows after commit and is best effort.
- **Kafka is not used yet.** There is one service and no other consumer. `NotificationCreated` is the place to connect it later.
- **Ratings** open for both sides when the first agreed visit has ended, and stay open if someone cancels after it, so cancelling does not avoid a bad rating. `booking.accepted_at` tells a real visit from a cancelled request. Only averages are shown, never who gave what. She sees the client's average before she answers.
- **Sign-in** is phone + password with a signed token (JWT, 30 days).
- **Phones are verified by a code** when registering and when choosing a new password, not at each sign-in. The code has 6 digits, works once, for 10 minutes, and locks after 5 wrong tries.
- **Passwords** need 8 characters, or 4 in SMS test mode, so that the demo accounts can use `demo`.
- **The SMS company is replaceable.** `CodeSender` is the only link to it. `MicropayCodeSender` lets [Micropay](https://site.micropay.co.il/api/otp.php) create, send and check the codes; `TestCodeSender` sends nothing and shows the code on the screen. There is no default provider, so test mode cannot be switched on by forgetting a setting.
- **Paid messages are protected**: Israeli numbers only, one code a minute and 5 an hour per phone, 20 an hour per address, and a daily limit for the whole app. The counters live in memory: they restart with the server.
- **A new password signs out all devices.** Tokens issued before `app_user.tokens_valid_from` are refused. This costs one small query per request.
- **The code request says whether a number is registered.** Registration has to reveal that anyway, and it helps people who mistype.

## API reference

Base path `/api/v1`. Send `Authorization: Bearer <token>` unless marked *public*. Reads return the resource; writes return `{"success": true, "message": "...", "data": ...}`. Live documentation: `/swagger-ui.html`.

| Method and path | Who | Purpose |
|---|---|---|
| POST `/auth/phone` | public | Is this number registered? |
| POST `/auth/codes` | public | Sends a code to a phone |
| POST `/auth/register` | public | Needs the code. Returns token and user |
| POST `/auth/login` | public | Returns token and user |
| POST `/auth/password-reset` | public | Needs a code. Returns token and user |
| GET `/auth/settings` | public | `{"smsTestMode": false}` |
| GET, PUT `/me` | any | Name, WhatsApp, interface language |
| GET, PUT `/me/cleaner-profile` | cleaner | Languages, cities and prices, hours, contact |
| GET `/me/calendar?from=&to=` | cleaner | Visits, days off, working hours |
| POST `/me/days-off`, DELETE `/me/days-off/{day}` | cleaner | Days off |
| GET `/me/rating` | any | Own average and count |
| GET, PUT `/me/client-profile` | client | Home and usual time |
| GET `/cities` | public | City list in three languages |
| POST `/cities` | any | Add a missing city |
| GET `/cleaners` | public | Search |
| GET `/cleaners/{id}` | public | One public profile |
| POST `/bookings` | client | Send a request |
| GET `/bookings`, `/bookings/{id}` | both sides | Own requests |
| POST `/bookings/{id}/accept`, `/decline` | cleaner | Answer |
| PUT `/bookings/{id}/address` | client | Address of an agreed visit; she gets a notification |
| PUT `/bookings/{id}/rating` | both sides | 1–5 stars for the other side, after the first visit; can be changed |
| POST `/bookings/{id}/cancel` | both sides | Cancel, with all repetitions |
| GET `/notifications`, `/notifications/unread-count`; POST `/notifications/read-all` | any | In-app notifications |
| GET `/push/config` | public | Public VAPID key |
| POST `/push/subscriptions`, `/push/unsubscribe` | any | Phone notifications for this device |

**Check a number**: `POST /auth/phone`, limited per address like signing in, but counted apart.

```json
{"phone": "050-1234567"}
```
```json
{"success": true, "message": "Checked", "data": {"registered": true}}
```

**Send a code**: `POST /auth/codes`. Purpose: `REGISTER RESET_PASSWORD`. The language is used for the message.
```json
{"phone": "050-1234567", "purpose": "REGISTER", "uiLanguage": "HE"}
```
```json
{"success": true, "message": "Code sent", "data": {"channel": "SMS", "validMinutes": 10, "resendAfterSeconds": 60, "testCode": null}}
```
`channel` is `CALL` when the code is read out in a phone call. `testCode` is filled in test mode only.

**New password**: `POST /auth/password-reset` answers like registration.
```json
{"phone": "050-1234567", "code": "123456", "password": "at-least-8"}
```

**Register**: `POST /auth/register`. `name` and `whatsapp` are optional. Without a name, saving a cleaner profile or sending a request answers `NAME_MISSING` until `PUT /me` sets it.
```json
{"role": "CLEANER", "name": "Olena", "phone": "050-1234567", "whatsapp": "", "password": "at-least-8", "uiLanguage": "HE", "code": "123456"}
```
```json
{"success": true, "message": "Registered", "data": {"token": "eyJ...", "user": {"id": "…", "role": "CLEANER", "name": "Olena", "phone": "+972501234567", "whatsapp": "+972501234567", "uiLanguage": "HE"}}}
```

**Save a cleaner profile**: `PUT /me/cleaner-profile`
```json
{"about": "", "languages": ["HEBREW", "RUSSIAN"], "cities": [{"cityCode": "ashdod", "pricePerHour": 60, "transportPrice": 20}],
 "workDays": [{"dayOfWeek": "SUNDAY", "startTime": "08:00", "endTime": "16:00"}],
 "contactMethod": "WHATSAPP", "contactFrom": "09:00", "contactTo": "20:00", "visible": true}
```
Languages: `HEBREW RUSSIAN ENGLISH UKRAINIAN ROMANIAN GERMAN FRENCH YIDDISH`. Contact: `PHONE WHATSAPP SMS`.

**Search**: `GET /cleaners?city=ashdod&date=2027-01-05&time=09:00&durationMinutes=180&frequency=WEEKLY&languages=RUSSIAN&minRating=4`. Only `city` is required. `minRating` (0–5) leaves out those with a lower average or no ratings. Frequency: `ONE_TIME WEEKLY BIWEEKLY MONTHLY`.
```json
[{"cleaner": {"id": "…", "name": "Olena", "about": "", "languages": ["HEBREW"], "cities": [], "workDays": []}, "pricePerHour": 60, "transportPrice": 20, "visitTotal": 200}]
```

**Request**: `POST /bookings`
```json
{"cleanerId": "…", "cityCode": "ashdod", "address": "Herzl 1", "latitude": null, "longitude": null,
 "startDate": "2027-01-05", "startTime": "09:00", "durationMinutes": 180, "frequency": "WEEKLY", "note": ""}
```

The same request while the first is waiting answers 409 `DUPLICATE_REQUEST`; with `"resend": true` it updates the waiting one and notifies her again.

`address`, `latitude` and `longitude` may be left out. After she agrees, `PUT /bookings/{id}/address` with `{"address": "Herzl 1, apt 2", "latitude": null, "longitude": null}` returns the booking. Before that it answers 409 `STATUS_CHANGED`.

**Agree**: `POST /bookings/{id}/accept` returns the booking, now with the contact and location:
```json
{"success": true, "message": "Accepted", "data": {"status": "ACCEPTED", "contact": {"name": "Dana", "phone": "+972…", "whatsapp": "+972…"},
 "location": {"address": "Herzl 1", "googleMapsUrl": "https://www.google.com/maps/search/?api=1&query=…"}}}
```

**Rate**: `PUT /bookings/{id}/rating` with `{"stars": 5}` returns the booking. Before the first visit has ended it answers 409 `RATING_NOT_OPEN`. Bookings contain `canRate`, `myRating` and `otherRating` (`{"average": 4.7, "count": 3}`); search results contain `cleaner.rating`.

**Errors** always look like this; the frontend translates `code` (full list in `ErrorCode.java`):
```json
{"status": 409, "error": "Conflict", "code": "TIME_CONFLICT", "message": "…", "fields": {}, "timestamp": "…"}
```

## Database schema

| Table | Contents |
|---|---|
| `app_user` | Name, phone (unique), WhatsApp, password hash, role, language, `tokens_valid_from` |
| `cleaner_profile` | About, contact method and hours, visible |
| `cleaner_language`, `cleaner_city`, `cleaner_work_day`, `cleaner_day_off` | Her languages, prices per city, weekly hours, days off |
| `client_profile` | Home city, address, location, usual time |
| `booking` | Request or agreed visit, with its price at that time |
| `rating` | Stars from one side of a booking to the other, one for each side |
| `notification`, `push_subscription` | Messages, and devices that receive them |
| `city` | Names in Hebrew, Russian, English; `added_by` is set for cities added in the app |

## Environment variables

| Name | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | none, required | Signs tokens, 32+ characters. Changing it signs everyone out |
| `JWT_TTL` | `30d` | Token lifetime |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local database | PostgreSQL |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` | empty | Phone notifications; empty turns them off |
| `VAPID_SUBJECT` | `https://mnjlabs.com` | Contact shown to push services |
| `SMS_PROVIDER` | none, required (`test` in the `local` profile) | `micropay` sends real codes; `test` shows them on the screen |
| `MICROPAY_TOKEN` | empty | Required for `micropay` |
| `MICROPAY_SENDER` | empty | Sender name approved by Micropay; empty uses their default |
| `MICROPAY_CHANNEL` | `sms` | `sms`, `vms` (call) or `auto`, see below |
| `SMS_DAILY_LIMIT` | 300 | Most codes sent in one day |
| `RATE_LIMIT_CODES` | 20 | Codes per hour per address |
| `CORS_ORIGINS` | empty | Only if the web app calls this API from another address |
| `RATE_LIMIT_AUTH`, `RATE_LIMIT_WRITES` | 20, 60 | Requests per minute per address |
| `PORT` | 8090 | |

Locally, VAPID keys can also be kept in the git-ignored `secrets.local.yml` under `app.push.public-key` and `private-key`.

## Running locally

Needs JDK 21, Maven and Docker.

```powershell
docker compose up -d db
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
node scripts/demo-data.mjs   # optional: 12 invented cleaning ladies (4 in Ashdod, 6 in Ariel) and 1 client, password: demo
docker exec -i zoheret-db-1 psql -U zoheret --single-transaction -f - < scripts/demo-ratings.sql   # optional, in Git Bash: past visits with stars
mvn verify                   # tests, on a real PostgreSQL in Docker
```

## Docker

Copy `.env.example` to `.env`, fill in `JWT_SECRET`, then `docker compose --profile full up -d --build`.

### Real SMS with Micropay

1. Open an account at Micropay and buy an SMS package.
2. In their menu, open the account and sub-manager page (ניהול חשבון ותתי מנהלים), then API tokens (טוקנים לממשקים). Create a token with the SMS permission (שירותי סמס).
3. In `.env`, set `SMS_PROVIDER=micropay` and paste the token after `MICROPAY_TOKEN=`. Git ignores this file; never share it.
4. Run `docker compose --profile full up -d`.

Kosher phones cannot receive SMS. With `MICROPAY_CHANNEL=auto` Micropay calls them and reads the code aloud. This needs their voice service, a voice package and the telephony permission (שירותי טלפוניה) on the token. Without the active voice service, `auto` sends nothing at all, not even SMS.

## AWS

Runs at https://orderaclean.mnjlabs.com together with zoheret-web. Resources, scripts, DNS and the site password: [deploy/aws](deploy/aws/README.md).

## Kubernetes

Create the secret (see `k8s/secret.example.yaml`), set the database address and image in `k8s/api.yaml`, then `kubectl apply -f k8s/api.yaml`. The manifests have not been run on a cluster yet. Rate limits are counted per replica.

## Troubleshooting

| Problem | Solution |
|---|---|
| `JWT_SECRET must have at least 32 characters` | Set `JWT_SECRET`, or use the `local` profile |
| Connection refused on 5436 | `docker compose up -d db` |
| 403 `Invalid CORS request` | Add the web address to `CORS_ORIGINS`, or call through the web app's proxy |
| Log says `VAPID keys are not set` | Phone notifications are off; in-app ones still work |
| Tests cannot find Docker | Start Docker Desktop |
| `SMS_PROVIDER must be micropay or test` | Set `SMS_PROVIDER` |
| `MICROPAY_TOKEN is required` | Paste the token in `.env`, or use `SMS_PROVIDER=test` |
| "Codes cannot be sent right now", log says `Micropay refused the request` | The log line gives Micropay's reason: token, permission, balance or voice service |
| Log says `The daily limit of … codes is reached` | Check for abuse, then raise `SMS_DAILY_LIMIT` |
| 429 on sign-in | Wait a minute, or 15 minutes after 10 wrong passwords |
