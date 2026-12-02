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

- **Java JDK 21 LTS** (`C:\Program Files\Java\jdk-21.0.10`) — required for Spring Boot 3.4.4 / Mockito / ByteBuddy compatibility (system default JDK 25.0.4 fails Mockito instrumentation on ByteBuddy 1.15.11)
- **Apache Maven** `3.9.16`
- **Node.js** `v24.12.0` & **npm** `11.6.2`
- **PostgreSQL** `19.0` running on `localhost:5432` with database `ecommerce_db`

---

## Environment Configuration

Never commit actual `.env` files or database credentials.

### Backend (`backend\.env`)
Spring Boot loads variables automatically from `backend\.env` via `DotenvEnvironmentPostProcessor` (searching `.env` and `backend\.env`) before resolving `application.yml`, while OS environment variables always take precedence.

Create `backend\.env` from `backend\.env.example`:
```cmd
cd backend
copy .env.example .env
```
Update `DB_PASSWORD` in `backend\.env`:
```env
SERVER_PORT=8080
DB_URL=jdbc:postgresql://localhost:5432/ecommerce_db
DB_USERNAME=postgres
DB_PASSWORD=YOUR_LOCAL_POSTGRES_PASSWORD
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://localhost:5174
```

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
set JAVA_HOME=C:\Program Files\Java\jdk-21.0.10
set PATH=%JAVA_HOME%\bin;%PATH%
mvn test
mvn spring-boot:run
```
Backend API will be available at:
- **Base URL:** `http://localhost:8080`
- **Health Check:** `http://localhost:8080/api/health`

To build an executable JAR and run it directly:
```cmd
cd backend
set JAVA_HOME=C:\Program Files\Java\jdk-21.0.10
set PATH=%JAVA_HOME%\bin;%PATH%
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
node --test src\services\*.test.js
npm run lint
npm run build
```

---

## Phase 1–4 Verification Endpoints & Pages

- **Customer Product Catalogue:** `http://localhost:5173/products` (root `/` redirects to `/products`)
- **Product Details:** `http://localhost:5173/products/:id`
- **Shopping Cart:** `http://localhost:5173/cart` *(guest cart using React Context + `localStorage` with live backend stock/price verification)*
- **Guest Checkout:** `http://localhost:5173/checkout` *(collects customer info & shipping address, prevents empty-cart checkout, clears cart only after backend confirmation)*
- **Order Confirmation:** `http://localhost:5173/order-confirmation/:orderNumber`
- **Guest Order Lookup:** `http://localhost:5173/orders/lookup` *(requires both Order Number and Customer Email)*
- **Admin Product Management (Local Dev Only):** `http://localhost:5173/admin/products`
- **System Health Page:** `http://localhost:5173/system-status`
- **Backend Health Endpoint:** `GET http://localhost:8080/api/health`
  - Executes `SELECT 1, current_database()` against PostgreSQL via the configured `DataSource`.
  - Returns `"status": "UP"` with `"database.databaseProduct": "PostgreSQL"`, `"database.databaseName": "ecommerce_db"`, and sanitized JDBC URL (`jdbc:postgresql://localhost:5432/ecommerce_db`).
- **Product REST Endpoints:**
  - `GET /api/products` (supports `search`, `category`, `active`, `includeInactive`, `sortBy`, `sortDir`, `page`, `size`)
  - `GET /api/products/{id}`
  - `GET /api/products/categories`
  - `POST /api/products`
  - `PUT /api/products/{id}`
  - `DELETE /api/products/{id}` *(soft-deletes by setting `active=false`)*
- **Order REST Endpoints (Phase 4):**
  - `POST /api/orders` *(recalculates authoritative INR totals on the backend, enforces `PESSIMISTIC_WRITE` row locks in sorted product-ID order, decrements stock transactionally, persists snapshots to `orders` and `order_items`, and supports `idempotencyKey` retries)*
  - `POST /api/orders/lookup` *(requires matching `orderNumber` and `customerEmail`)*
  - `GET /api/orders/{orderNumber}?email=...` *(requires `email` query parameter; returns `400 Bad Request` without it)*
  - `GET /api/orders` *(returns `403 Forbidden` by default; optional dev-only summary list requires `app.orders.dev-list-enabled=true`)*

> **Security Notes:**
> - Product admin routes (`/admin/products` and product `POST`/`PUT`/`DELETE`) remain open for local Phase 2 development only.
> - Guest order access requires both `orderNumber` and `customerEmail`; public order listing (`GET /api/orders`) is disabled (`403`) until user authentication and role-based access control are implemented in Phase 5.
