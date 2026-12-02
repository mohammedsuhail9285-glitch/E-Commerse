-- Phase 1 PostgreSQL initialization script
-- Run as a PostgreSQL superuser (e.g., psql -U postgres -f database/init.sql)

CREATE DATABASE ecommerce_db
    WITH
    ENCODING = 'UTF8'
    LC_COLLATE = 'English_United States.1252'
    LC_CTYPE = 'English_United States.1252'
    TEMPLATE = template0;
