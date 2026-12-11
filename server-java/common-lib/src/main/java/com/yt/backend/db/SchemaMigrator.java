package com.yt.backend.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Chay DDL bang tai khoan owner rieng, roi ap chinh sach quyen theo bang.
 *
 * Mo hinh tai khoan PostgreSQL (tao boi docker/postgres-roles.sql), voi moi database {@code <db>}:
 * <ul>
 *   <li>{@code <db>_owner}  (LOGIN) so huu bang, chi dung luc khoi dong de CREATE TABLE / INDEX</li>
 *   <li>{@code <db>_read}   SELECT tren moi bang</li>
 *   <li>{@code <db>_write}  INSERT, UPDATE tren moi bang (tru bang append-only: chi INSERT)</li>
 *   <li>{@code <db>_delete} DELETE chi tren cac bang ma service thuc su can xoa</li>
 * </ul>
 * Tai khoan service ({@code <svc>_app}) = read + write + delete, khong co quyen DDL / DROP / TRUNCATE.
 *
 * Khong cau hinh tai khoan owner (chay local bang superuser) -> DDL chay bang datasource chinh,
 * chinh sach quyen bi bo qua neu cac role chua ton tai.
 */
public final class SchemaMigrator {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrator.class);
    private static final Pattern IDENT = Pattern.compile("[a-z_][a-z0-9_]*");

    private final JdbcClient ddl;
    private final boolean separateOwner;

    private SchemaMigrator(JdbcClient ddl, boolean separateOwner) {
        this.ddl = ddl;
        this.separateOwner = separateOwner;
    }

    /**
     * @param appJdbc       ket noi cua service (tai khoan app)
     * @param url           JDBC url cua database
     * @param ownerUser     tai khoan owner (rong -> dung appJdbc)
     * @param ownerPassword mat khau owner
     */
    public static SchemaMigrator create(JdbcClient appJdbc, String url, String ownerUser, String ownerPassword) {
        if (ownerUser == null || ownerUser.isBlank()) {
            return new SchemaMigrator(appJdbc, false);
        }
        DriverManagerDataSource ds = new DriverManagerDataSource(url, ownerUser, ownerPassword == null ? "" : ownerPassword);
        return new SchemaMigrator(JdbcClient.create(ds), true);
    }

    /**
     * @param statements DDL (CREATE TABLE / INDEX IF NOT EXISTS ...)
     * @param deletable  bang duoc phep DELETE; moi bang khac bi thu hoi quyen DELETE
     * @param appendOnly bang chi duoc INSERT (vd. nhat ky audit): thu hoi UPDATE
     */
    public void migrate(List<String> statements, Collection<String> deletable, Collection<String> appendOnly) {
        for (String sql : statements) {
            ddl.sql(sql).update();
        }
        applyPermissions(deletable, appendOnly);
    }

    private void applyPermissions(Collection<String> deletable, Collection<String> appendOnly) {
        String db = ddl.sql("SELECT current_database()").query(String.class).single();
        String deleteRole = db + "_delete";
        String writeRole = db + "_write";
        if (!roleExists(deleteRole) || !roleExists(writeRole)) {
            if (separateOwner) {
                log.warn("Thieu role {} / {}: chua chay docker/postgres-roles.sql?", deleteRole, writeRole);
            }
            return;
        }
        ddl.sql("REVOKE DELETE ON ALL TABLES IN SCHEMA public FROM " + ident(deleteRole)).update();
        for (String table : deletable) {
            ddl.sql("GRANT DELETE ON TABLE " + ident(table) + " TO " + ident(deleteRole)).update();
        }
        for (String table : appendOnly) {
            ddl.sql("REVOKE UPDATE ON TABLE " + ident(table) + " FROM " + ident(writeRole)).update();
        }
        log.info("Quyen DB {}: DELETE chi tren {}, append-only {}", db, deletable, appendOnly);
    }

    private boolean roleExists(String role) {
        return ddl.sql("SELECT COUNT(*) FROM pg_roles WHERE rolname = ?").param(role).query(Long.class).single() > 0;
    }

    private static String ident(String name) {
        if (!IDENT.matcher(name).matches()) throw new IllegalArgumentException("Ten khong hop le: " + name);
        return name;
    }
}
