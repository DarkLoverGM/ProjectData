-- =============================================================================
-- Phan quyen PostgreSQL theo vai tro (least privilege). Chay lai bao nhieu lan cung duoc.
-- Chay boi container `db-roles` (docker-compose) bang superuser, TRUOC khi cac service khoi dong.
--
-- Voi moi database <db> (auth_db, payment_db, admin_db):
--   <db>_read    NOLOGIN  SELECT
--   <db>_write   NOLOGIN  INSERT, UPDATE
--   <db>_delete  NOLOGIN  DELETE - chi tren bang service khai bao (SchemaMigrator trong service ap dung)
--   <db>_owner   LOGIN    so huu bang = toan quyen TRONG database do (DDL luc service khoi dong)
--
-- Tai khoan dang nhap:
--   auth_app / payment_app / admin_app  = read + write + delete cua DB minh (service dung)
--   yt_readonly                         = read cua ca 3 DB (debug, bao cao)
--   superuser (POSTGRES_USER)           = chi dung khi can cuu ho; khong service nao dung
--
-- Bien psql bat buoc: auth_owner_pw auth_app_pw payment_owner_pw payment_app_pw
--                     admin_owner_pw admin_app_pw readonly_pw
-- =============================================================================
\set ON_ERROR_STOP on
SET client_min_messages = warning;

-- ---------- Group roles (khong dang nhap duoc) ----------
SELECT format('CREATE ROLE %I NOLOGIN', r)
FROM unnest(ARRAY[
    'auth_db_read', 'auth_db_write', 'auth_db_delete',
    'payment_db_read', 'payment_db_write', 'payment_db_delete',
    'admin_db_read', 'admin_db_write', 'admin_db_delete']) AS r
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) \gexec

-- ---------- Login roles ----------
SELECT format('CREATE ROLE %I LOGIN', r)
FROM unnest(ARRAY[
    'auth_db_owner', 'payment_db_owner', 'admin_db_owner',
    'auth_app', 'payment_app', 'admin_app', 'yt_readonly']) AS r
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) \gexec

-- Mat khau dong bo voi bien moi truong moi lan chay; khong ai duoc tao DB / role / la superuser
ALTER ROLE auth_db_owner    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'auth_owner_pw';
ALTER ROLE payment_db_owner LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'payment_owner_pw';
ALTER ROLE admin_db_owner   LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'admin_owner_pw';
ALTER ROLE auth_app         LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'auth_app_pw';
ALTER ROLE payment_app      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'payment_app_pw';
ALTER ROLE admin_app        LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'admin_app_pw';
ALTER ROLE yt_readonly      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD :'readonly_pw';

-- Tai khoan chi doc: mac dinh moi transaction la read-only, gioi han thoi gian query
ALTER ROLE yt_readonly SET default_transaction_read_only = on;
ALTER ROLE yt_readonly SET statement_timeout = '30s';

GRANT auth_db_read, auth_db_write, auth_db_delete          TO auth_app;
GRANT payment_db_read, payment_db_write, payment_db_delete TO payment_app;
GRANT admin_db_read, admin_db_write, admin_db_delete       TO admin_app;
GRANT auth_db_read, payment_db_read, admin_db_read         TO yt_readonly;

-- ---------- Database: chi role cua DB do moi ket noi duoc ----------
REVOKE ALL ON DATABASE postgres FROM PUBLIC;

REVOKE ALL ON DATABASE auth_db FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE auth_db TO auth_db_owner;
GRANT CONNECT ON DATABASE auth_db TO auth_db_read, auth_db_write, auth_db_delete;

REVOKE ALL ON DATABASE payment_db FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE payment_db TO payment_db_owner;
GRANT CONNECT ON DATABASE payment_db TO payment_db_read, payment_db_write, payment_db_delete;

REVOKE ALL ON DATABASE admin_db FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE admin_db TO admin_db_owner;
GRANT CONNECT ON DATABASE admin_db TO admin_db_read, admin_db_write, admin_db_delete;

-- ---------- Schema + bang trong tung database ----------
\set db auth_db
\ir postgres-roles-db.sql
\set db payment_db
\ir postgres-roles-db.sql
\set db admin_db
\ir postgres-roles-db.sql
