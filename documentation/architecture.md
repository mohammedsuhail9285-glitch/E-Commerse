# ShopSphere Architecture & Design Blueprint

## 1. Layered Architecture
- **Frontend (`frontend/`)**: React.js (JavaScript, Vite), Tailwind CSS, React Router DOM, Axios, React Context API (`AuthContext`, `CartContext`, `WishlistContext`), Lucide React.
- **Backend (`backend/`)**: Java 21 + Spring Boot 3.4.4 layered architecture (`Controller -> Service -> Repository -> PostgreSQL`), Spring Data JPA / Hibernate (`ddl-auto: update` in development), DTO request/response boundaries, Bean Validation, centralized `@RestControllerAdvice` exception handling, Spring Security + JWT + BCrypt.
- **Database (`PostgreSQL 19.0`)**: Normalized relational schema with primary keys, foreign keys, unique constraints, indexes, and audit timestamps (`created_at`, `updated_at`).
- **External Services**: Razorpay (server-authoritative order creation, signature verification, webhook verification) and Cloudinary (upload, URL persistence, replacement, deletion).

## 2. Planned PostgreSQL Entities & Relationships
1. `users` <-> `roles` (`user_roles` many-to-many with `CUSTOMER`, `ADMIN`)
2. `users` 1:N `addresses`
3. `categories` 1:N `products`
4. `users` 1:1 `carts` 1:N `cart_items` N:1 `products`
5. `users` 1:N `wishlists` N:1 `products` (unique `(user_id, product_id)`)
6. `users` 1:N `orders` 1:N `order_items` N:1 `products`
7. `orders` 1:1 / 1:N `payments` (tracks Razorpay order/payment IDs and verification status; never stores card details)

## 3. Planned REST API Surface
- **Health**: `GET /api/health` (implemented in Phase 1 using JDBC `SELECT 1, current_database()`)
- **Auth**: `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`
- **Products**: `GET /api/products`, `GET /api/products/{id}`, `GET /api/products/search`, `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}`
- **Categories**: `GET /api/categories`, `POST /api/categories`, `PUT /api/categories/{id}`, `DELETE /api/categories/{id}`
- **Cart**: `GET /api/cart`, `POST /api/cart/items`, `PUT /api/cart/items/{id}`, `DELETE /api/cart/items/{id}`, `DELETE /api/cart`
- **Wishlist**: `GET /api/wishlist`, `POST /api/wishlist/{productId}`, `DELETE /api/wishlist/{productId}`
- **Orders & Payments**: `POST /api/orders`, `GET /api/orders/my-orders`, `GET /api/orders/{id}`, `PUT /api/orders/{id}/cancel`, Razorpay verify & webhook endpoints
- **Admin**: `GET /api/admin/dashboard`, `GET /api/admin/users`, `GET /api/admin/orders`, `PUT /api/admin/orders/{id}/status`, Cloudinary image upload/delete endpoints
