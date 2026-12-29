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
k8s/                              Kubernetes manifests
```

## Architecture

```
zoheret-web ──/api──> controllers ─> services ─> repositories ─> PostgreSQL
                                        └─ after commit ─> PushSender ─> Google / Apple / Mozilla push ─> phone
```

- **Privacy lives in one place.** `BookingService.toResponse` decides who sees what. Until she agrees, the client's name, phone and address are not in the response at all. Cancelling hides them again. Search never contains phones.
- **No double booking.** Accepting locks her profile row, then checks for conflicts, so two simultaneous answers cannot both succeed.
- **Repeating visits** are stored as one row (start + frequency), not as many dates. "Monthly" means every 4 weeks, so the weekday stays the same.
- **Search** narrows by city in SQL and checks the calendar in Java, using the same rules as booking. This suits hundreds of cleaning ladies per city; beyond that, move the checks into SQL.
- **A day off** is checked against the first visit of a request only, not later repetitions.
- **Prices are copied** into the request when it is sent, so later changes do not affect it.
- **Notifications** are saved in the same transaction as the change. The push follows after commit and is best effort.
- **Kafka is not used yet.** There is one service and no other consumer. `NotificationCreated` is the place to connect it later.
- **Sign-in** is phone + password with a signed token (JWT, 30 days). Phone ownership is **not verified** yet, because that needs an SMS provider.

## API reference

Base path `/api/v1`. Send `Authorization: Bearer <token>` unless marked *public*. Reads return the resource; writes return `{"success": true, "message": "...", "data": ...}`. Live documentation: `/swagger-ui.html`.

| Method and path | Who | Purpose |
|---|---|---|
| POST `/auth/register`, `/auth/login` | public | Returns token and user |
| GET, PUT `/me` | any | Name, WhatsApp, interface language |
| GET, PUT `/me/cleaner-profile` | cleaner | Languages, cities and prices, hours, contact |
| GET `/me/calendar?from=&to=` | cleaner | Visits, days off, working hours |
| POST `/me/days-off`, DELETE `/me/days-off/{day}` | cleaner | Days off |
| GET, PUT `/me/client-profile` | client | Home and usual time |
| GET `/cities` | public | City list in three languages |
| POST `/cities` | any | Add a missing city |
| GET `/cleaners` | public | Search |
| GET `/cleaners/{id}` | public | One public profile |
| POST `/bookings` | client | Send a request |
| GET `/bookings`, `/bookings/{id}` | both sides | Own requests |
| POST `/bookings/{id}/accept`, `/decline` | cleaner | Answer |
| POST `/bookings/{id}/cancel` | both sides | Cancel, with all repetitions |
| GET `/notifications`, `/notifications/unread-count`; POST `/notifications/read-all` | any | In-app notifications |
| GET `/push/config` | public | Public VAPID key |
| POST `/push/subscriptions`, `/push/unsubscribe` | any | Phone notifications for this device |

**Register**: `POST /auth/register`
```json
{"role": "CLEANER", "name": "Olena", "phone": "050-1234567", "whatsapp": "", "password": "at-least-8", "uiLanguage": "HE"}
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

**Search**: `GET /cleaners?city=ashdod&date=2027-01-05&time=09:00&durationMinutes=180&frequency=WEEKLY&languages=RUSSIAN`. Only `city` is required. Frequency: `ONE_TIME WEEKLY BIWEEKLY MONTHLY`.
```json
[{"cleaner": {"id": "…", "name": "Olena", "about": "", "languages": ["HEBREW"], "cities": [], "workDays": []}, "pricePerHour": 60, "transportPrice": 20, "visitTotal": 200}]
```

**Request**: `POST /bookings`
```json
{"cleanerId": "…", "cityCode": "ashdod", "address": "Herzl 1", "latitude": null, "longitude": null,
 "startDate": "2027-01-05", "startTime": "09:00", "durationMinutes": 180, "frequency": "WEEKLY", "note": ""}
```

**Agree**: `POST /bookings/{id}/accept` returns the booking, now with the contact and location:
```json
{"success": true, "message": "Accepted", "data": {"status": "ACCEPTED", "contact": {"name": "Dana", "phone": "+972…", "whatsapp": "+972…"},
 "location": {"address": "Herzl 1", "googleMapsUrl": "https://www.google.com/maps/search/?api=1&query=…"}}}
```

**Errors** always look like this; the frontend translates `code` (full list in `ErrorCode.java`):
```json
{"status": 409, "error": "Conflict", "code": "TIME_CONFLICT", "message": "…", "fields": {}, "timestamp": "…"}
```

## Database schema

| Table | Contents |
|---|---|
| `app_user` | Name, phone (unique), WhatsApp, password hash, role, language |
| `cleaner_profile` | About, contact method and hours, visible |
| `cleaner_language`, `cleaner_city`, `cleaner_work_day`, `cleaner_day_off` | Her languages, prices per city, weekly hours, days off |
| `client_profile` | Home city, address, location, usual time |
| `booking` | Request or agreed visit, with its price at that time |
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
| `CORS_ORIGINS` | empty | Only if the web app calls this API from another address |
| `RATE_LIMIT_AUTH`, `RATE_LIMIT_WRITES` | 20, 60 | Requests per minute per address |
| `PORT` | 8090 | |

Locally, VAPID keys can also be kept in the git-ignored `secrets.local.yml` under `app.push.public-key` and `private-key`.

## Running locally

Needs JDK 21, Maven and Docker.

```powershell
docker compose up -d db
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
node scripts/demo-data.mjs   # optional invented people, see the file for sign-in details
mvn verify                   # tests, on a real PostgreSQL in Docker
```

## Docker

Copy `.env.example` to `.env`, fill in `JWT_SECRET`, then `docker compose --profile full up -d --build`.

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
| 429 on sign-in | Wait a minute, or 15 minutes after 10 wrong passwords |
