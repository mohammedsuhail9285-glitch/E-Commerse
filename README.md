# ShopSphere — Full-Stack E-Commerce Application

A modern, production-oriented full-stack E-Commerce platform built with **React.js + Vite + Tailwind CSS**, **Java Spring Boot**, and **PostgreSQL (Spring Data JPA / Hibernate)**, using **Indian Rupees (INR ₹)** as the store currency.

---

## Project Structure

```text
E-Commerse/
├── frontend/          # React.js (Vite + JavaScript + Tailwind CSS)
├── backend/           # Java Spring Boot (Maven + Spring Data JPA + PostgreSQL)
├── database/          # PostgreSQL initialization scripts and schema documentation
├── documentation/     # Architecture, schema, and API reference docs
├── .gitignore
└── README.md
```

---

## Prerequisites (Verified Local Environment)

- **Java JDK 25** — required by `backend/pom.xml` (`java.version=25`)
- **Apache Maven** `3.9.16`
- **Node.js** `24.x` & npm (CI uses Node 24)
- **PostgreSQL** `19.0` running on `localhost:5432` with database `ecommerce_db`

---

## Environment Configuration

Never commit actual `.env` files or database credentials.

### Backend (`backend\.env`)
Spring Boot loads variables automatically from `backend\.env` via `DotenvEnvironmentPostProcessor` (searching `.env` and `backend\.env`) before resolving `application.yml`, while OS environment variables always take precedence.

The local dotenv file is ignored for `prod`/`production`; those profiles require explicit environment variables and do not fall back to local development credentials.

Create `backend\.env` from `backend\.env.example`:
```cmd
cd backend
copy .env.example .env
```
Update `DB_PASSWORD` and security settings in `backend\.env`:
```env
SERVER_PORT=8080
DB_URL=jdbc:postgresql://localhost:5432/ecommerce_db
DB_USERNAME=postgres
DB_PASSWORD=YOUR_LOCAL_POSTGRES_PASSWORD
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://localhost:5174
JWT_SECRET=REPLACE_WITH_AT_LEAST_32_CHAR_RANDOM_JWT_SECRET
# Optional initial ADMIN bootstrap (environment-only):
# ADMIN_BOOTSTRAP_EMAIL=admin@shopsphere.local
# ADMIN_BOOTSTRAP_PASSWORD=ReplaceWithStrongAdminPassword123
# Razorpay Test Mode credentials (never expose Key Secret in frontend or commit to Git):
RAZORPAY_KEY_ID=rzp_test_your_key_id
RAZORPAY_KEY_SECRET=your_razorpay_test_key_secret
RAZORPAY_WEBHOOK_SECRET=your_razorpay_webhook_secret
```
*(If `JWT_SECRET` is omitted locally, `JwtService` generates an ephemeral in-memory 256-bit HS256 signing key per startup; set a persistent `JWT_SECRET` in `backend\.env` so login sessions survive restarts.)*

### Frontend (`frontend\.env`)
Create `frontend\.env` from `frontend\.env.example`:
```cmd
cd frontend
copy .env.example .env
```
Default local configuration:
```env
VITE_API_BASE_URL=http://localhost:8080/api
VITE_RAZORPAY_KEY_ID=rzp_test_your_key_id
```

---

## Windows CMD Commands to Run the Application

### 1. Setup PostgreSQL Database
Ensure PostgreSQL is running on `localhost:5432` and `ecommerce_db` exists:
```cmd
psql -U postgres -c "CREATE DATABASE ecommerce_db;"
```

### 2. Run Backend Tests & Start Spring Boot API
Open a **Windows CMD** window in `d:\E-Commerse`:
```cmd
cd backend
mvn test
mvn spring-boot:run
```
Backend API will be available at:
- **Base URL:** `http://localhost:8080`
- **Health Check:** `http://localhost:8080/api/health`

To build an executable JAR and run it directly:
```cmd
cd backend
mvn package
java -jar target\ecommerce-backend-0.0.1-SNAPSHOT.jar
```

### 3. Install Dependencies & Start React Frontend
Open a **second Windows CMD** window in `d:\E-Commerse`:
```cmd
cd frontend
npm install
npm run dev
```
Frontend will start on:
- **Default URL:** `http://localhost:5173` (or `http://localhost:5174` if `5173` is already in use)

To lint, run unit tests, and create a production build:
```cmd
cd frontend
npm test
npm run lint
npm run build
```

## Verification Status

- Backend unit/controller/service tests and frontend unit tests, lint, production build, and mocked Playwright smoke tests have been run locally.
- Flyway V1–V10, upgrade/backfill, JPA validation, COD constraint behavior, stock concurrency, and payout concurrency have partial/targeted local PostgreSQL evidence against the isolated `shopsphere_phase7a_test` database.
- `.github/workflows/ci.yml` provides hosted CI jobs, but a GitHub-hosted run has not been executed or reported here.
- Razorpay sandbox, Cloudinary sandbox, Docker image execution, real remote database migration, remote deployment, and live production/provider E2E verification remain manual external checks.
- Playwright tests use mocked API responses and are smoke coverage, not evidence of real backend/provider integration.

---

## Phase 1–7 Verification Endpoints & Pages

- **Customer Product Catalogue:** `http://localhost:5173/products` (root `/` redirects to `/products`)
- **Product Details:** `http://localhost:5173/products/:id`
- **Shopping Cart:** `http://localhost:5173/cart` *(guest cart using React Context + `localStorage` with live backend stock/price verification)*
- **Checkout — Cash on Delivery (COD) & Razorpay:** `http://localhost:5173/checkout`
  - **Cash on Delivery (Phase 6A — Default, no gateway credentials required):** Places an order immediately via `POST /api/orders` with `paymentMethod = COD`, `status = PLACED`, and `paymentStatus = UNPAID`, deducts stock once under pessimistic row locks, writes a `CASH_ON_DELIVERY` / `UNPAID` ledger row in `payments`, supports idempotency keys, and clears the cart after server confirmation.
  - **Online Payment via Razorpay Test Mode (Phase 6):** Creates a `PENDING_PAYMENT` order, calculates paise authoritatively on the backend, opens Razorpay Checkout, verifies signature server-side, clears cart only after verified capture, and supports safe retry or reservation cancellation.
- **Order Confirmation & Guest Lookup:** `http://localhost:5173/order-confirmation/:orderNumber` and `http://localhost:5173/orders/lookup` *(displays Payment Method `COD`/`Razorpay`, Payment Status `UNPAID`/`PAID`, and Order Status)*
- **Authentication & Customer Account:**
  - `http://localhost:5173/login` *(Sign In)*
  - `http://localhost:5173/register` *(Register new `CUSTOMER` account)*
  - `http://localhost:5173/account` *(Protected route — customer profile & personal order history with payment method and status)*
- **Admin Dashboard & Order Management (Phase 7 — `ADMIN` role required):**
  - `http://localhost:5173/admin/dashboard` *(KPI overview cards, DB-aggregated paid revenue excluding unpaid COD orders, status breakdown summary, and recent orders)*
  - `http://localhost:5173/admin/orders` *(Paginated order management table with search by order number or customer email, filters for order status / payment method / payment status, and newest/oldest sorting)*
  - `http://localhost:5173/admin/orders/:orderNumber` *(Full order inspection + safe lifecycle transitions with confirmation dialogs and atomic stock restoration on cancellation)*
  - `http://localhost:5173/admin/products` *(Protected route — `ADMIN` product management)*
- **System Health Page:** `http://localhost:5173/system-status`
- **Backend Health Endpoint:** `GET http://localhost:8080/api/health`
  - Executes `SELECT 1, current_database()` against PostgreSQL via the configured `DataSource`.
- **Authentication REST Endpoints (Phase 5):**
  - `POST /api/auth/register` *(creates a `CUSTOMER` user with BCrypt password hashing and issues an `HttpOnly`, `SameSite=Lax` JWT cookie `shopsphere_auth`; rejects duplicate emails with `409 Conflict`)*
  - `POST /api/auth/login` *(verifies email + BCrypt password and sets the `HttpOnly` JWT session cookie)*
  - `POST /api/auth/logout` *(clears `shopsphere_auth` cookie and revokes token JTI)*
  - `GET /api/auth/me` *(authenticated — returns current user profile without password hash)*
- **Product REST Endpoints:**
  - Public read: `GET /api/products`, `GET /api/products/{id}`, `GET /api/products/categories` *(inactive product views require `ADMIN`)*
  - Admin-only writes: `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}`
- **Order REST Endpoints (Phase 4 + Phase 5 + Phase 6A):**
  - `POST /api/orders` *(Cash on Delivery checkout — public guest checkout OR linked automatically to signed-in `users.id`; sets `paymentMethod=COD`, `paymentStatus=UNPAID`, `status=PLACED`, deducts stock once, records a `CASH_ON_DELIVERY` ledger row, and rejects `paymentMethod=RAZORPAY` which must use `/api/payments/create-order`)*
  - `POST /api/orders/lookup` *(verified guest lookup requiring `orderNumber` + `customerEmail`)*
  - `GET /api/orders/my-orders` & `GET /api/orders/my-orders/{orderNumber}` *(authenticated customer's own orders; prevents cross-customer access with `403`)*
  - `GET /api/orders/{orderNumber}` *(allows authenticated owner/`ADMIN`, or verified guest with `?email=...`)*
  - `GET /api/orders` *(`ADMIN` role only)*
- **Razorpay Payment REST Endpoints (Phase 6):**
  - `POST /api/payments/create-order` *(reserves inventory once under `PENDING_PAYMENT`, computes INR paise authoritatively from PostgreSQL, calls Razorpay Orders API, and returns public `keyId` + `razorpayOrderId`; supports safe retries via `existingOrderNumber` without double stock decrement)*
  - `POST /api/payments/verify` *(verifies HMAC-SHA256 payment signature server-side, marks payment `PAID` + order `CONFIRMED` idempotently, and prevents cross-order/cross-customer tampering)*
  - `POST /api/payments/failure` *(records failed or user-dismissed checkout attempts without marking orders paid)*
  - `POST /api/payments/orders/{orderNumber}/cancel` *(explicitly cancels an unpaid `PENDING_PAYMENT` order and restores reserved inventory once)*
  - `POST /api/payments/webhook` *(cryptographically verifies `X-Razorpay-Signature` with `RAZORPAY_WEBHOOK_SECRET` and handles `payment.captured`, `order.paid`, and `payment.failed` idempotently)*

- **Admin Dashboard & Order Management REST Endpoints (Phase 7 — `ADMIN` role required):**
  - `GET /api/admin/dashboard/stats` *(database-aggregated order counts by status & payment method, paid-only revenue excluding unpaid COD/cancelled orders, registered customer count, and product counts)*
  - `GET /api/admin/orders` *(paginated, sortable order summaries supporting `search`, `status`, `paymentMethod`, `paymentStatus`, `sortDir`, `page`, and `size`)*
  - `GET /api/admin/orders/{orderNumber}` *(full admin order details including customer details, shipping address, line items, and `allowedNextStatuses`)*
  - `PATCH /api/admin/orders/{orderNumber}/status` *(validates strict lifecycle transitions under pessimistic row lock, restores stock once on unshipped cancellation without modifying verified or unpaid COD payment records, and never marks COD orders `PAID` on `DELIVERED`)*

> **Security Notes:**
> - Self-registration (`POST /api/auth/register`) always assigns `Role.CUSTOMER`; client-supplied roles are ignored.
> - Passwords are hashed with BCrypt; JWTs are signed with HS256 and stored in an `HttpOnly`, `SameSite=Lax` cookie (with `Bearer` fallback) rather than browser `localStorage`.
> - Admin endpoints and `/admin/products` enforce `ROLE_ADMIN` both in Spring Security and React Router guards.
> - `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET` stay strictly on the backend (`backend/.env`); payment amounts are never trusted from the frontend.
