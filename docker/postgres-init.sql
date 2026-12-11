-- Polyglot Database-per-Service initialization for PostgreSQL 16
-- Phase 1 active: payment_db (used exclusively by payment-service)
-- Phase 2 ready:  auth_db, admin_db

CREATE DATABASE payment_db;
CREATE DATABASE auth_db;
CREATE DATABASE admin_db;
