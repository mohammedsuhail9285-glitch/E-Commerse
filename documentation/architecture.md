# ShopSphere Architecture & Design Blueprint

## 1. Layered Architecture
- **Frontend (`frontend/`)**: React 19 (JavaScript, Vite), Tailwind CSS, React Router DOM, Axios, React Context API (`AuthContext`, `CartContext`), Lucide React.
- **Backend (`backend/`)**: Java 25 + Spring Boot 4.2 layered architecture (`Controller -> Service -> Repository -> PostgreSQL`), Spring Data JPA / Hibernate (`ddl-auto: validate` with Flyway migrations), DTO request/response boundaries, Bean Validation, centralized exception handling, Spring Security + JWT + BCrypt.
- **Database (`PostgreSQL 19.0`)**: Normalized relational schema with primary keys, foreign keys, unique constraints, indexes, and audit timestamps (`created_at`, `updated_at`).
- **External Services**: Razorpay (server-authoritative order creation, signature verification, webhook verification) and Cloudinary (upload, URL persistence, replacement, deletion).

## 2. PostgreSQL Entities & Relationships
1. `users` <-> `roles` (`user_roles` many-to-many with `CUSTOMER`, `ADMIN`)
2. `users` 1:N `addresses`
3. `categories` 1:N `products`
4. `users` 1:1 `carts` 1:N `cart_items` N:1 `products`
5. `users` 1:N `orders` 1:N `order_items` N:1 `products`
6. `orders` 1:1 / 1:N `payments` (tracks Razorpay order/payment IDs and verification status; never stores card details)
7. `users` 1:N `sellers`, `sellers` 1:N `products`, `sellers` 1:N `seller_orders`

## 3. Implemented REST API Surface
- **Health**: `GET /api/health` (implemented in Phase 1 using JDBC `SELECT 1, current_database()`)
- **Auth**: `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`
- **Products**: `GET /api/products`, `GET /api/products/{id}`, `GET /api/products/search`, `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}`
- **Categories**: `GET /api/products/categories`
- **Cart**: guest/local cart behavior is primarily implemented in the frontend; verify server-backed cart endpoints before documenting a persistent cart contract
- **Orders & Payments**: `POST /api/orders`, `GET /api/orders/my-orders`, `GET /api/orders/{id}`, `POST /api/payments/create-order`, `POST /api/payments/verify`, `POST /api/payments/webhook`
- **Seller/Admin/Financial/Returns/Reviews**: implemented under `/api/seller/**`, `/api/admin/**`, `/api/returns/**`, `/api/reviews/**`, and notification endpoints

This API summary describes source implementation only. It does not assert external
Razorpay, Cloudinary, hosted CI, Docker, remote PostgreSQL, or production deployment verification.
