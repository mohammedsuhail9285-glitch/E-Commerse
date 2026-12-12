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
generation to make local schema changes. The migration chain is V1–V10:

- V1 baseline
- V2–V6 seller, moderation, and COD/fulfillment foundation
- V7–V8 financial ledger and payout foundation
- V9 returns/refunds
- V10 product reviews and notifications

Apply migrations only to an explicitly approved local test or development target.
Do not point normal or automated setup at `ecommerce_db` for destructive verification.
The isolated Phase 7A test database is `shopsphere_phase7a_test`.

V9 introduces the returns/refunds domain and configurable global, category, and product
return-policy scopes. ShopSphere's initial return window is seven calendar days from
delivery (configurable through `RETURN_WINDOW_DAYS`). Return requests should be accepted
only after product/category policy is configured; refund execution follows administrator
inspection and approval. Refund provider outcomes must be confirmed before recording
seller ledger adjustments.

### PostgreSQL 19 / Flyway compatibility

Targeted local PostgreSQL 19.0 verification used Flyway V1–V10 and JPA validation
against only `shopsphere_phase7a_test`. Flyway logs a compatibility warning because
PostgreSQL 19 is newer than the PostgreSQL versions it had verified in the recorded run.
Treat that as a tooling compatibility warning, not as proof of a migration failure.
Recheck Flyway support and migration behavior before upgrading or relying on
PostgreSQL 19-specific features.
