# Architecture

```
 Customer portal (Angular)      Merchant portal (Angular)
 kahvi-salon.vercel.app/user    kahvi-salon-merchant.vercel.app
            \                         /
             \                       /
              +--  REST + JWT  -----+
                       |
              Spring Boot API  (kahvi-salon-backend/)
              kahvi-salon-api.vercel.app/api
                       |
        +--------------+---------------+
        |              |               |
   PostgreSQL       Payments          SMS
   (Neon, Flyway)   Razorpay/Stripe/  Twilio / mock
                    demo checkout
```

- **kahvi-salon-frontend/**: one Angular 20 codebase built twice: customer routes (`app.routes.ts`) and merchant routes (`app.routes.merchant.ts`).
- **kahvi-salon-backend/**: Spring Boot 3 / Java 21. Roles: ADMIN, STAFF, CUSTOMER. Flyway migrations V1 to V12.
- **Sync**: both portals call the same API and database, so a booking made by a customer appears on the merchant dashboard immediately.
- **Booking**: slots are computed server-side; a row lock plus a PostgreSQL exclusion constraint prevent double booking. Taken times are returned as `busy` and shown greyed out.
- **Notifications**: booking received / confirmed / changed / cancelled are saved as in-app notifications and sent by SMS when the customer opted in. A reminder goes out 5 hours before the visit (`GET /api/internal/cron/sms`, called every 5 minutes by `.github/workflows/reminders.yml`).
