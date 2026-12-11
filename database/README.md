# Database Setup (PostgreSQL)

## Phase 1 Configuration

The backend uses **Spring Data JPA / Hibernate** with the **PostgreSQL JDBC Driver**, configured via environment variables loaded from `backend/.env` or OS environment variables.

1. Ensure PostgreSQL (`19.0` verified) is running on `localhost:5432`.
2. Ensure `ecommerce_db` exists:
   ```cmd
   psql -U postgres -c "CREATE DATABASE ecommerce_db;"
   ```
3. Copy `backend\.env.example` to `backend\.env` and set your local password in `DB_PASSWORD`:
   ```env
   SERVER_PORT=8080
   DB_URL=jdbc:postgresql://localhost:5432/ecommerce_db
   DB_USERNAME=postgres
   DB_PASSWORD=YOUR_LOCAL_POSTGRES_PASSWORD
   ```

Flyway manages the schema. Keep Hibernate on `ddl-auto=validate`; do not use schema
generation to make local schema changes. The Phase 4 financial schema is versioned
through V7 (ledger and payouts) and V8 (payment review resolution cycles and unique
bank transfer references). Apply migrations only to the local `ecommerce_db` target.

V9 introduces the returns/refunds domain and configurable global, category, and product
return-policy scopes. ShopSphere's initial return window is seven calendar days from
delivery (configurable through `RETURN_WINDOW_DAYS`). Return requests should be accepted
only after product/category policy is configured; refund execution follows administrator
inspection and approval. Refund provider outcomes must be confirmed before recording
seller ledger adjustments.

### PostgreSQL 19 / Flyway compatibility

The local database was verified as PostgreSQL 19.0 and the V1–V8 migrations and JPA
schema validation succeeded against it. Flyway logs a compatibility warning because
PostgreSQL 19 is newer than the PostgreSQL versions it has verified. Treat that as a
tooling compatibility warning, not as proof of a migration failure; recheck Flyway
support before upgrading or relying on PostgreSQL 19-specific features.
