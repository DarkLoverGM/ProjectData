-- Phan quyen ben trong 1 database. Duoc goi tu postgres-roles.sql voi bien :db
\connect :db
SET client_min_messages = warning;
\set owner :db _owner
\set rd :db _read
\set wr :db _write
\set dl :db _delete

-- Chi owner duoc tao bang trong schema public
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO :"owner";
GRANT USAGE ON SCHEMA public TO :"rd", :"wr", :"dl";

-- Bang cu (tao boi superuser truoc khi co phan quyen): chuyen cho owner + cap quyen co ban 1 lan.
-- Bang da thuoc owner thi bo qua, de khong ghi de chinh sach rieng (vd. admin_audit append-only).
SELECT format('ALTER TABLE public.%I OWNER TO %I', tablename, :'owner'),
       format('GRANT SELECT ON public.%I TO %I', tablename, :'rd'),
       format('GRANT INSERT, UPDATE ON public.%I TO %I', tablename, :'wr')
FROM pg_tables
WHERE schemaname = 'public' AND tableowner <> :'owner' \gexec

-- Bang moi do owner tao: tu dong cap SELECT / INSERT, UPDATE. DELETE do service cap theo tung bang.
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT SELECT ON TABLES TO :"rd";
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT INSERT, UPDATE ON TABLES TO :"wr";
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT SELECT ON SEQUENCES TO :"rd";
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO :"wr";
