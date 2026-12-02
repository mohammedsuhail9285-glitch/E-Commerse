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

Schema tables and entity mappings will be added in Phase 3 & Phase 4.
