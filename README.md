# Kahvi Beauty Salon (Kahvi Hair Salon Inc.) — Website, Booking & Admin

Full-stack application for **Kahvi Hair Salon Inc.** (518 W Boughton Rd, Bolingbrook, IL · +1 (630) 759-3950):
public website, dynamic online booking, SMS notifications and a secure admin dashboard.

| Layer | Tech |
|---|---|
| Frontend (`kahvi-salon-frontend`) | Angular 20 (standalone components, lazy routes, signals, Reactive Forms, RxJS, functional guards/interceptors), TypeScript, SCSS |
| Backend (`kahvi-salon-backend`) | Java 21, Spring Boot 3.5, Spring Web / Data JPA / Security, JWT (jjwt), Bean Validation, Flyway, springdoc-openapi, Twilio SDK |
| Database | PostgreSQL 16 (Flyway migrations, UUID keys, `btree_gist` exclusion constraint) |

Two independent apps that talk only over REST. All business times use **America/Chicago** (DST-safe); instants are stored as UTC `timestamptz`.

## Status: what is verified and what is not

| Area | Status |
|---|---|
| Backend: 55 automated tests (unit, Mockito, PostgreSQL integration, concurrency) | ✅ passing |
| Frontend: 37 Karma/Jasmine tests | ✅ passing |
| Browser E2E (Playwright → Angular → Spring → PostgreSQL): browse, book, confirmation, secure lookup, admin login, confirm, SMS log | ✅ 24/24 passing |
| Production build (`ng build`, `mvn package`), prod profile boot, Swagger | ✅ verified |
| Real SMS through Twilio | ⚠️ **not tested** (no credentials). Mock provider is tested; Twilio code is written but unexercised. |
| Docker / Docker Compose / Testcontainers | ⚠️ **written but not run** (Docker could not start on the dev machine: WSL not installed). Integration tests ran against a local PostgreSQL instead. |
| Deployment to Vercel / Render / managed Postgres | ⚠️ **not performed.** Config is provided; follow *Deployment* below. |

## Content that must come from the business (nothing was invented)

- **Opening hours** are seeded as *provisional* (Mon/Tue/Thu/Fri 10–8, Sat 9–5, Wed & Sun closed). The site shows a "provisional" note until the owner ticks *verified* in **Admin → Settings → Opening hours**.
- **Prices** are empty → the site shows **"Contact salon for pricing"**. Set prices in **Admin → Services**.
- **Durations** are starting defaults (e.g. 30 min men's cut, 3 h balayage) and are needed for scheduling — review them.
- **Specialists:** none are seeded in production. Add real staff + working hours in **Admin → Staff**. (The `dev` profile creates one clearly-labelled "Demo Specialist (placeholder)" so the flow can be demonstrated.)
- **Reviews** on the home page are clearly marked placeholders. Replace with verified reviews.
- **Photos:** no licensed photography is bundled. Cards show monogram placeholders. Upload service/gallery photos in the admin, and drop a hero photo at `kahvi-salon-frontend/public/images/hero.jpg` (it is picked up automatically; a gradient shows without it).
- **Waxing** is not listed (only add it in Admin → Services once the salon confirms it).
- **About page** copy is deliberately generic; no history/qualifications were invented.

## Screenshots

| Login (customer, staff and admin) | Customer dashboard |
|---|---|
| ![Login](docs/screenshots/login.png) | ![Dashboard](docs/screenshots/customer-dashboard.png) |

| Booking with busy slots | Booking confirmation |
|---|---|
| ![Busy slots](docs/screenshots/booking-busy-slots.png) | ![Confirmation](docs/screenshots/booking-confirmation.png) |

Where to find the login code: page in [`kahvi-salon-frontend/src/app/features/account/auth-page.ts`](kahvi-salon-frontend/src/app/features/account/auth-page.ts), merchant sign-in in [`kahvi-salon-frontend/src/app/features/admin/login/admin-login.ts`](kahvi-salon-frontend/src/app/features/admin/login/admin-login.ts), API in [`kahvi-salon-backend/src/main/java/com/kahvi/salon/service/impl/AuthServiceImpl.java`](kahvi-salon-backend/src/main/java/com/kahvi/salon/service/impl/AuthServiceImpl.java).

## Project layout

```
kahvi-salon/
├─ kahvi-salon-backend/            Spring Boot API
│  ├─ src/main/java/com/kahvi/salon/
│  │  ├─ config/  controller/  service/ (+impl/)  repository/  entity/  dto/
│  │  ├─ mapper/  security/  exception/  scheduler/  sms/  validation/
│  ├─ src/main/resources/{application*.yml, db/migration/V1__baseline.sql, V2__core_schema.sql}
│  ├─ src/test/java/...            unit + integration tests
│  ├─ Dockerfile  .env.example
├─ kahvi-salon-frontend/           Angular app
│  ├─ src/app/{core, shared, features/{home,about,services,gallery,contact,booking,admin}}
│  ├─ e2e/booking.e2e.mjs          Playwright end-to-end test
│  ├─ Dockerfile nginx.conf vercel.json netlify.toml .env.example
├─ docs/               architecture.md + screenshots/
├─ .github/workflows/  reminders.yml (5-minute reminder trigger)
├─ docker-compose.yml  .env.example  README.md
```

## Key design decisions

- **Double-booking prevention, three layers:** (1) bookings take a row lock (`SELECT … FOR UPDATE`) on the specialist, (2) the exact slot is **re-validated server-side** against live hours/breaks/holidays/appointments inside that lock, (3) a PostgreSQL **exclusion constraint** (`appointments_no_overlap`, `tstzrange` + `btree_gist`) rejects overlapping active appointments even if app logic is bypassed. Tested with 16 simultaneous requests for one slot → exactly 1 succeeds, 15 get HTTP 409; and "any specialist" with two specialists → exactly 2 succeed.
- **Availability is never hard-coded in Angular.** `GET /api/appointments/availability` computes slots from business hours ∩ specialist hours − breaks − existing bookings (+ buffer), minimum notice, advance limit, holidays. The calendar in the UI only greys out days that can never be bookable; real times always come from the API.
- **Server is the authority** for price, duration, status and roles. The booking request contains no price/duration/status; extra fields are ignored (tested). Appointments snapshot the price at booking time.
- **Customer lookup** requires **reference number + booking phone**; mismatches return a generic 404 and the response omits email/phone.
- **Revenue** on the dashboard counts only payments an admin explicitly records when completing an appointment — never estimated from prices.
- **SMS:** `SmsService` interface → `MockSmsService` (default) / `TwilioSmsService`. Messages are sent *after* the DB transaction commits, only to customers who ticked consent, logged in `sms_logs` with a unique `dedupe_key` (no duplicates), retried with backoff (3 attempts, retryable errors only). A scheduler sends reminders ~24 h ahead (configurable); bookings made inside the window skip the reminder.
- **Auth:** BCrypt (cost 12), stateless JWT, role re-checked from the database on every request, per-IP rate limits on login / booking / lookup / cancel / contact, CORS locked to configured origins, parameterised queries only, no stack traces in responses, uploads validated by file signature.
- **Deviation from the brief:** the UI uses hand-written SCSS (design tokens in `src/styles/`) rather than Angular Material or Tailwind, to keep the premium look fully custom and the bundle small (≈93 kB gzipped initial).

## Local setup

### Prerequisites
JDK 21, Maven 3.9+, Node 22 (Angular 20 needs ≥ 20.19), PostgreSQL 16 (or Docker).

### 1. Database
```sql
CREATE ROLE kahvi LOGIN PASSWORD 'choose-a-password';
CREATE DATABASE kahvi_salon OWNER kahvi;
```
Flyway creates the schema on first start (never Hibernate; `ddl-auto: validate`).

### 2. Backend
```bash
cd kahvi-salon-backend
export DB_PASSWORD=choose-a-password
export ADMIN_BOOTSTRAP_EMAIL=owner@example.com            # first start only
export ADMIN_BOOTSTRAP_PASSWORD='a-strong-12+char-pass'   # no default exists anywhere
mvn spring-boot:run                                       # dev profile: mock SMS + demo specialist
```
API: <http://localhost:8080> · Swagger UI: <http://localhost:8080/swagger-ui.html> · OpenAPI JSON: `/v3/api-docs`.
(Windows PowerShell: `$env:DB_PASSWORD="..."` etc.)

### 3. Frontend
```bash
cd kahvi-salon-frontend
npm install
npm start            # http://localhost:4200 (talks to http://localhost:8080/api, see src/environments)
```
Merchant portal (separate site): `npm run start:merchant`, then <http://localhost:4300/admin/login>.

### 4. Or everything with Docker (untested here)
```bash
cp .env.example .env     # fill in secrets
docker compose up --build
```

## First admin account
There is no default password. On startup, **only if the users table is empty**, the backend creates an ADMIN from `ADMIN_BOOTSTRAP_EMAIL` / `ADMIN_BOOTSTRAP_PASSWORD` (≥12 chars). Remove those variables afterwards. Additional admins: `POST /api/auth/register` (ADMIN token required).

## SMS: switching from mock to real Twilio
Without credentials the app logs "[MOCK SMS]" lines and records them in the SMS log (Admin → Messages & SMS). To send real texts set **backend environment variables only** (never in Angular):

```
TWILIO_ACCOUNT_SID=ACxxxxxxxx
TWILIO_AUTH_TOKEN=xxxxxxxx
TWILIO_FROM_NUMBER=+1XXXXXXXXXX        # or TWILIO_MESSAGING_SERVICE_SID=MGxxxx
```
Restart; the log line `SMS provider: Twilio` confirms it (Admin → Settings → SMS also shows the active provider).

**Compliance (US):** Twilio requires **A2P 10DLC registration** (or toll-free verification) before US business SMS is delivered reliably. The booking form collects explicit, optional consent with disclosure (purpose, frequency, rates, STOP). Twilio handles STOP/HELP automatically on registered senders. Consent is stored per appointment/customer with a timestamp, and no SMS is sent without it. Have counsel review the wording before launch.

Messages: booked ("we received your request"), **confirmed** (`Hi [Name], your appointment at Kahvi Beauty Salon is confirmed for [Date] at [Time]. Service: [Service]. We look forward to seeing you!`), cancelled, rescheduled, and a reminder ~24 h before.

## Admin dashboard (`/admin`)
Dashboard (totals, today, upcoming, pending, completed, cancelled, no-show, recorded revenue) · Appointments (search by name/mobile/reference; filter by date, service, specialist, status; confirm, reschedule, cancel, complete with payment, no-show, details) · Services (add/edit/deactivate/delete, categories, price, duration, description, photo) · Staff (hours per weekday, breaks, specialization, active) · Gallery (upload/edit/delete by category) · Settings (opening hours, holidays, booking advance/notice/buffer/slot interval/cancellation rules, contact details, SMS) · Messages & SMS log.

## API overview
Full interactive docs in Swagger. Highlights:

| | |
|---|---|
| Public | `GET /api/services`, `/api/services/{id}`, `/api/staff`, `/api/gallery`, `/api/settings/{public,business-hours,holidays}`, `GET /api/appointments/availability?serviceId&staffId&date`, `POST /api/appointments`, `GET /api/appointments/{ref}?phone=`, `POST /api/appointments/{ref}/cancel`, `POST /api/contact` |
| Auth | `POST /api/auth/login`, `POST /api/auth/register` (admin), `GET /api/auth/me` |
| Admin (JWT, ROLE_ADMIN) | `/api/admin/services`, `/service-categories`, `/staff`, `/gallery`, `/uploads`, `/appointments` (+ `/{id}/confirm\|reschedule\|cancel\|complete\|no-show`), `/dashboard/summary`, `/settings/{business-hours,booking,contact,sms,holidays}`, `/contact-messages`, `/sms-logs` |

Statuses: `PENDING → CONFIRMED → COMPLETED`, plus `CANCELLED`, `NO_SHOW`. Errors share one JSON shape (`status`, `message`, `fieldErrors`).

## Testing
```bash
# Backend: unit + integration. Integration tests need a PostgreSQL database `kahvi_salon_test`
# (defaults: user kahvi / password kahvi_dev_password; override with TEST_DB_URL/USERNAME/PASSWORD).
cd kahvi-salon-backend && mvn test
USE_TESTCONTAINERS=true mvn test        # alternative: throw-away Docker PostgreSQL (needs Docker; not run here)

# Frontend unit tests
cd kahvi-salon-frontend && npm test -- --watch=false --browsers=ChromeHeadless

# End-to-end (start backend + `npm start` first; needs Chrome)
E2E_ADMIN_EMAIL=... E2E_ADMIN_PASSWORD=... npm run e2e
```

## Deployment

**Order:** database → backend → frontend (the frontend needs the backend URL; the backend needs the frontend URL for CORS).

1. **Managed PostgreSQL** (Render, Railway, AWS RDS, Neon, Supabase…). Create a DB; the user must be allowed to `CREATE EXTENSION btree_gist` (trusted extension in PG 13+ for the DB owner).
2. **Backend** (Render / Railway / AWS): deploy `kahvi-salon-backend` using its `Dockerfile` (or `mvn package` + `java -jar`). Set: `SPRING_PROFILES_ACTIVE=prod`, `DB_HOST`, `DB_PORT`, `DB_NAME` (or `SPRING_DATASOURCE_URL` with a full `jdbc:postgresql://…` URL), `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (32+ chars; the app refuses to start without it in prod), `CORS_ALLOWED_ORIGINS=https://your-site.vercel.app`, `PUBLIC_BASE_URL=https://your-api.example.com`, `ADMIN_BOOTSTRAP_EMAIL/PASSWORD` (first deploy only, then remove), optional Twilio variables. Mount a **persistent disk** at `UPLOAD_DIR` (default `/data/uploads` in Docker) or uploaded photos vanish on redeploy. Health check: `/actuator/health`. Run **one instance** (rate limiting and reminders are per-instance; reminders are duplicate-safe, rate limits are not shared).
3. **Frontend** (Vercel or Netlify): project root `kahvi-salon-frontend`; set env var `API_URL=https://your-api.example.com/api`; build command `npm run build:prod` (already in `vercel.json` / `netlify.toml`), output `dist/kahvi-salon-frontend/browser`. SPA rewrites are configured so `/admin/login` and deep links work.
4. Verify: open the site, check `/swagger-ui.html`, log in at `/admin/login`.

Swagger UI is enabled in all profiles; to hide it in production set `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false`.

## Pre-launch checklist
- [ ] Confirm opening hours with the owner → tick *verified*
- [ ] Add real specialists + working hours/breaks
- [ ] Set prices (or leave "Contact salon for pricing") and review durations
- [ ] Upload service photos, gallery photos, hero image
- [ ] Replace review placeholders with verified reviews (or remove the section)
- [ ] Set strong `JWT_SECRET`; remove `ADMIN_BOOTSTRAP_*` after first start
- [ ] Twilio: register A2P 10DLC / verify sender, set env vars, send a real test booking
- [ ] Review SMS consent wording and cancellation policy text
- [ ] Back up the database; schedule automated backups with the DB provider

## Known limitations
- JWT is kept in `sessionStorage` (cleared when the tab closes); the backend re-validates the user and role on every call. No refresh tokens / password reset flow yet (admins can be re-created via `/api/auth/register`).
- Rate limiting is in-memory (per instance).
- One working window per weekday per specialist (use breaks for split shifts).
- Customer self-service is lookup + cancel; rescheduling is done by the salon (admin) and the customer is notified by SMS.
- No online payments: payments are recorded manually by the admin at completion.

## Online payments (Stripe) and cancellations
- At booking, customers choose **Pay at the salon** (default) or **Pay online by card**. Online payment is offered only when Stripe is configured **and** the service has a real price. The amount is always taken from the database price at booking time, never from the browser.
- Card payment uses **Stripe Checkout** (Stripe's hosted page), so card details never touch this system. A signed **webhook** (`POST /api/payments/stripe/webhook`, signature verified, replay-protected, amount and currency checked, idempotent) marks the booking paid and records the payment.
- An unpaid online booking holds its time slot for **35 minutes**, then is cancelled automatically (also on Stripe's `checkout.session.expired`).
- The admin sees, for every booking: the payment mode chosen (online card / at the salon), the status (UNPAID / PAID / REFUND_DUE / REFUNDED) and how it was actually collected (online, cash, card in salon, other). When completing an in-salon booking the admin records the amount and method.
- **Customer cancellations** show immediately in the admin (status, "by customer", cancel reason) and raise a bell alert (and an SMS to the owner if configured). If the customer had paid online, the booking is flagged **REFUND DUE**: refund the customer in your Stripe dashboard, then click **Mark refunded** (the payment then stops counting as revenue). Money is never moved automatically.
- Without Stripe keys the online option is hidden in production. For local demos set `PAYMENTS_MOCK=true` (the dev profile does) to use a fake payment page.

**Enable Stripe:** create a Stripe account; add a webhook endpoint `https://<backend>/api/payments/stripe/webhook` for `checkout.session.completed` and `checkout.session.expired`; then set `STRIPE_SECRET_KEY` (`sk_test_…` first), `STRIPE_WEBHOOK_SECRET` (`whsec_…`) and `APP_BASE_URL` (your website URL) on the backend and redeploy. Test with Stripe's test card `4242 4242 4242 4242`. Use test keys until you have verified the whole flow.

## Two portals, one backend (customer site + merchant site)
The web app is built as **two separate sites from one codebase**. They have different addresses and different code, and they stay in sync because both talk to the **same backend API and database**.

| | Customer portal | Merchant portal |
|---|---|---|
| Who | Salon customers | The salon owner and staff |
| Live address | https://kahvi-salon.vercel.app | https://kahvi-salon-merchant.vercel.app (sign in at `/admin/login`) |
| Contains | Home, About, Services, Gallery, Contact, Booking, Payment, Find my appointment | Dashboard, Appointments, Customers, Services, Staff, Gallery, Reviews, Settings, Messages & SMS |
| Admin code shipped? | **No** | n/a |
| Customer pages shipped? | n/a | **No** (and `noindex`, so search engines skip it) |
| Vercel project | `kahvi-salon` | `kahvi-salon-merchant` |
| Build target | `npm run build:prod` | `npm run build:merchant` (`APP_TARGET=merchant`) |
| Local dev | `npm start` (port 4200) | `npm run start:merchant` (port 4300) |

**How they sync:** a booking, cancellation or payment on the customer site is written to the shared database by the backend, so the merchant site shows it immediately (and raises a bell alert). Changes the owner makes (services, prices, hours, staff) are what the customer site reads next. There is no copying between the sites.

**Live updates between the portals (no page reloads):**
- *Merchant -> customer:* when the salon confirms, reschedules, completes, marks no-show or cancels, a customer who has their booking open (confirmation page or "Find my appointment") sees it within ~15 s, with a plain-language banner ("the salon confirmed your appointment"), a progress tracker (Requested -> Confirmed -> Completed) and the new time/status. Customers who agreed to SMS also get a text for confirmations, changes and cancellations.
- *Customer -> merchant:* a new booking, a customer cancellation, a late-cancellation request (inside the policy window the online cancel is refused, but the salon is alerted to call), a payment or a refund due raise a pop-up + beep + Alerts badge + tab title count, and the open Appointments/Customers lists refresh themselves. Owner SMS (if a number is set in Settings -> New-booking alerts) is sent for the same events.
- Implemented with lightweight polling (15 s) so it works on serverless hosting; no WebSockets needed. Poll intervals: `ALERT_POLL_MS` (merchant) and `APPOINTMENT_POLL_MS` (customer).

**Sessions are isolated:** the admin login token lives only on the merchant site's origin, so a customer's browser on the customer site never holds admin credentials.

**Custom domains:** each Vercel project can have its own domain (e.g. `book.yoursalon.com` and `manage.yoursalon.com`). Then update `CUSTOMER_URL` / `MERCHANT_URL` (Vercel env vars on both projects), `APP_BASE_URL` and `CORS_ALLOWED_ORIGINS` (backend) and redeploy.

**Env vars (public, per Vercel project):** `API_URL`, `MERCHANT_URL`, `CUSTOMER_URL` on both; `APP_TARGET=merchant` on the merchant project only. Local live-data mode: `npm run start:live` and `npm run start:merchant:live`.

## Current production setup (Vercel + Neon)
- **Frontends:** two Vercel projects built from `kahvi-salon-frontend`: `kahvi-salon` (customer) and `kahvi-salon-merchant` (merchant), see above.
- **Backend:** Vercel project `kahvi-salon-api` (`kahvi-salon-backend`), deployed from its `Dockerfile` with Vercel's **Container runtime (beta)**. All settings are encrypted Vercel environment variables (see `kahvi-salon-backend/.env.example`).
- **Database:** Neon PostgreSQL. Use the **direct** host (no `-pooler`) with `DB_SSLMODE=require`; Flyway needs session-level locks.
- Deploy with the CLI: `vercel deploy --prod` inside each folder (frontend needs `--build-env API_URL=https://<backend>/api`).
- **Reminders:** serverless instances sleep, so `vercel.json` registers a cron that calls `GET /api/internal/cron/sms` (secured by `CRON_SECRET`; Vercel sends it automatically). On the Hobby plan Vercel cron runs at most once a day; on Pro, change the schedule in `kahvi-salon-backend/vercel.json` to e.g. `*/15 * * * *`.
- **Limits of this setup:** the container filesystem is ephemeral (`/tmp`), so photos uploaded in the admin do not persist (bundled service/gallery photos do); cold starts take several seconds; rate limiting is per instance. For uploads, use object storage (e.g. Vercel Blob, S3) before relying on the upload feature.


Daily development update.
## Service catalog (beauty salon)

The menu is a **beauty salon** catalog (Facial, Hair, Nails, Massage, Makeup, Threading, Waxing — 21 services) taken from the reference project <https://github.com/kavyanerella65/beauty-parlour-appointment-system> (MIT; see `THIRD_PARTY_NOTICES.md`), loaded by migration `V7__beauty_salon_catalog.sql`. Prices are intentionally empty (the reference used rupees) so the site shows "Contact salon for pricing" until the owner sets prices in **Admin → Services**. Replace the sample photos in `public/images` with the salon's own before a commercial launch.

## Chat assistant

A floating chat widget on the customer site calls `POST /api/chat` (rate-limited, no login). Answers come only from the salon's own data (services, durations, contact, hours status) and never invent prices or hours. Optional: set `ANTHROPIC_API_KEY` (and `AI_MODEL`) on the backend so Claude phrases the answers from that same data; without a key a built-in keyword assistant answers. The home page stats band shows real counts (services, categories, specialists), not marketing numbers.

## Customer accounts, Razorpay and the analytics dashboard

- **Customer accounts:** `POST /api/auth/register-customer` / `POST /api/auth/login` (role `CUSTOMER`, migration `V8`). A customer sees only bookings made with the same email **and** phone (`GET /api/me/appointments`) and can never call `/api/admin/**`. The merchant portal refuses non-admin logins. There is no email verification yet.
- **Online payments:** set `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` (+ `RAZORPAY_WEBHOOK_SECRET`) to use Razorpay (popup checkout, server-side HMAC verification at `/api/payments/razorpay/verify` and `/webhook`); it takes priority over Stripe. Your Razorpay account must be allowed to charge USD. Tested with signed payloads only, not against Razorpay's live API.
- **Merchant dashboard** (`/api/admin/dashboard/analytics|calendar|daily`): monthly booking calendar, daily report, sales by hour and weekday, day-by-day trend, service / specialist / customer breakdowns, new vs returning customers, payment methods. Revenue is only payments actually recorded (never estimated).

## Google sign-in, customer dashboard, sample team

- **Continue with Google:** create an OAuth 2.0 *Web* client in Google Cloud Console, add your customer site URL as an authorised JavaScript origin, then set `GOOGLE_CLIENT_ID` on the backend (it is public, not a secret). The backend validates the ID token with Google, checks the audience and verified email, and only ever creates/logs in `CUSTOMER` accounts (an email that belongs to an admin/staff account is refused). The button stays hidden until the id is set.
- **After login** customers land on `/account`: welcome card, Total/Done/Active/Cancelled tiles and recent activity. Google sign-ups add their mobile number there so their bookings (matched by email + phone) appear.
- **Pay after booking:** the confirmation page offers "Pay online now" for any unpaid pay-at-salon booking when a payment provider is connected and the service has a price.
- **Sample team (V9):** 5 placeholder specialists with stock portraits (`public/images/team/`, see CREDITS.md). Replace them in Merchant portal -> Staff. Their earnings appear under *Dashboard -> Specialists & earnings* as bookings are paid.

## Unified sign-in, demo credentials and the staff dashboard

- **One sign-in page** (`/login` on the customer site, JWT): customers go to their dashboard; **admin and staff** sign in on the same page and are continued on the merchant portal (the session is handed over in the URL fragment, which is stripped immediately). Staff land on `/staff` (their own appointments, call links, today/month earnings); admins on `/admin/dashboard`.
- **Staff accounts:** an admin creates a user with role `STAFF`; the `users.staff_id` column links it to a specialist (`V10`).
- **Demo credentials (DEMO ONLY):** with `DEMO_ACCOUNTS=true` the backend creates `admin@kahvi.demo`, `staff@kahvi.demo`, `customer@kahvi.demo` and publishes their passwords on the sign-in page. **Anyone can use the demo admin account, which has full access to the merchant data.** Set `DEMO_ACCOUNTS=false` (the default) and redeploy before real customers use the site, then optionally delete those three users.

## Prices (USD) and dashboard money

- **Service prices** (`V11`): all 21 services have starting USD prices converted from the reference menu (rupees at about 85 INR per USD, whole dollars, $5 floor for threading). They are **placeholders**; set real prices in Merchant portal -> Services. With a price set, customers can pay online once Razorpay/Stripe is connected.
- **Dashboard money** is cash collected: payments are counted on the day and hour they were *recorded* (not the appointment date), so "Collected today", the daily report, sales by hour/weekday, the earnings graph, and the payment record all agree with all-time revenue.
- Admin search by reference no longer matches unrelated phone numbers (phone matching only applies to phone-like search text).

## One domain, two portals

`npm run build:site` (frontend) builds both apps into `dist/site`: **`<domain>/user`** is the customer site (browse, book, view/cancel appointments) and **`<domain>/merchant`** is the merchant admin portal (bookings, customers, reports). `/` redirects to `/user`. Each app is built with its own base href, and shared images live at `<domain>/images`. Build env: `API_URL`, `CUSTOMER_URL=https://<domain>/user`, `MERCHANT_URL=https://<domain>/merchant`; on the backend set `APP_BASE_URL=https://<domain>/user` (payment return links). Local development still uses two dev servers (ports 4200 and 4300).

**Two portals, two addresses, one backend:** besides the path-based setup above, the merchant portal is also deployed on its own address (`https://kahvi-salon-merchant.vercel.app`, built with `npm run build:merchant`). Both portals talk to the same API and database, so a booking made by a customer appears for the merchant immediately, and a merchant confirmation or cancellation shows up on the customer's page within seconds.

## Excel Data Import (merchant portal)

Admins can load historical POS exports from **Excel Data Import** in the merchant sidebar: drag in the `.xlsx`/`.xls` files, review the validation preview, then confirm. Nothing is written until confirmation; each file is imported once (SHA-256), existing rows are never overwritten, and only the `pos_*` history tables are touched (never live bookings or payments). The dashboard defaults to **All time** so imported history is visible, and the Payments table marks each row's source.
