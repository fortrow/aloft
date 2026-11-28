package io.extendedweb.aloft.server.db;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.DbConnection;
import com.fortrow.jflux.db.supporting.DbDriver;
import com.fortrow.jflux.db.supporting.QueryResults;
import com.fortrow.jflux.db.supporting.TableSchema;
import com.fortrow.jflux.db.supporting.sql.OrderBy;
import com.fortrow.jflux.db.supporting.sql.Record;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.model.AloftModelField;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Versioned schema migration manager for Aloft models backed by JFlux 1.2.1 {@link Db}.
 *
 * <p>Tracks applied migrations in {@value #MIGRATIONS_TABLE} with batch numbers, SHA-256 schema
 * checksums, column lists, and timestamps, enabling idempotent {@code aloft migrate [up]},
 * inspection via {@code aloft migrate status}, and batch rollback via {@code aloft migrate rollback [--steps N]}.
 */
public final class AloftMigrationManager {

    public static final String MIGRATIONS_TABLE = "_aloft_migrations";

    public record AppliedMigration(
            long id,
            String version,
            int batch,
            String modelName,
            String tableName,
            String checksum,
            String columnsJson,
            String appliedAt
    ) {}

    public enum StatusState {
        APPLIED,
        PENDING,
        MODIFIED
    }

    public record ModelMigrationStatus(
            String modelName,
            String tableName,
            StatusState state,
            String version,
            int batch,
            String currentChecksum,
            String appliedChecksum,
            String appliedAt
    ) {}

    public record UpReport(
            int batch,
            List<String> migratedTables,
            List<String> skippedTables,
            List<String> appliedVersions
    ) {
        public UpReport(int batch, List<String> migratedTables, List<String> skippedTables, List<String> appliedVersions) {
            this.batch = batch;
            this.migratedTables = Collections.unmodifiableList(new ArrayList<>(migratedTables));
            this.skippedTables = Collections.unmodifiableList(new ArrayList<>(skippedTables));
            this.appliedVersions = Collections.unmodifiableList(new ArrayList<>(appliedVersions));
        }
    }

    public record RollbackReport(
            List<Integer> rolledBackBatches,
            List<String> droppedTables,
            List<String> revertedVersions
    ) {
        public RollbackReport(List<Integer> rolledBackBatches, List<String> droppedTables, List<String> revertedVersions) {
            this.rolledBackBatches = Collections.unmodifiableList(new ArrayList<>(rolledBackBatches));
            this.droppedTables = Collections.unmodifiableList(new ArrayList<>(droppedTables));
            this.revertedVersions = Collections.unmodifiableList(new ArrayList<>(revertedVersions));
        }
    }

    private AloftMigrationManager() {}

    /** Ensures the {@value #MIGRATIONS_TABLE} tracking table exists in {@code db}. */
    public static void ensureMigrationsTable(Db db) {
        if (db == null) throw new IllegalArgumentException("Db connection is required");
        TableSchema[] cols = new TableSchema[]{
                new TableSchema("id", "integer", true, true, null),
                TableSchema.col("version", "varchar(128)", false),
                TableSchema.col("batch", "integer", false),
                TableSchema.col("model_name", "varchar(128)", false),
                TableSchema.col("table_name", "varchar(128)", false),
                TableSchema.col("checksum", "varchar(64)", false),
                TableSchema.col("columns_json", "text", true),
                TableSchema.col("applied_at", "varchar(48)", false)
        };
        db.query().createTable(MIGRATIONS_TABLE, cols).run();
    }

    /** Returns all recorded migration rows in chronological application order. */
    public static List<AppliedMigration> listApplied(Db db) {
        ensureMigrationsTable(db);
        QueryResults results = db.query()
                .table(MIGRATIONS_TABLE)
                .select("id", "version", "batch", "model_name", "table_name", "checksum", "columns_json", "applied_at")
                .orderBy("id", OrderBy.ASC)
                .get();
        List<AppliedMigration> out = new ArrayList<>();
        if (results == null || results.getList() == null) return out;
        for (Record r : results.getList()) {
            out.add(new AppliedMigration(
                    asLong(recordVal(r, "id")),
                    asStr(recordVal(r, "version")),
                    (int) asLong(recordVal(r, "batch")),
                    asStr(recordVal(r, "model_name")),
                    asStr(recordVal(r, "table_name")),
                    asStr(recordVal(r, "checksum")),
                    asStr(recordVal(r, "columns_json")),
                    asStr(recordVal(r, "applied_at"))
            ));
        }
        return out;
    }

    /**
     * Applies any pending or schema-modified model migrations in a new versioned batch.
     * Unchanged tables (matching schema checksum) are cleanly skipped.
     */
    public static UpReport migrateUp(List<_AloftModel> models, Db db) {
        ensureMigrationsTable(db);
        List<AppliedMigration> existing = listApplied(db);

        int maxBatch = 0;
        Map<String, AppliedMigration> latestByTable = new LinkedHashMap<>();
        for (AppliedMigration m : existing) {
            if (m.batch() > maxBatch) maxBatch = m.batch();
            latestByTable.put(m.tableName(), m);
        }

        int nextBatch = maxBatch + 1;
        int nextSeq = existing.size() + 1;
        List<String> migrated = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> versions = new ArrayList<>();

        for (_AloftModel model : models) {
            if (model == null) continue;
            String table = model.getTableName();
            String checksum = computeSchemaChecksum(model);
            String colsJson = encodeColumnsJson(model.getAllColumnNames());

            AppliedMigration prev = latestByTable.get(table);
            if (prev != null && checksum.equals(prev.checksum())) {
                skipped.add(table);
                continue;
            }

            // Create table if absent; if modified, also attempt additive ALTER TABLE for new columns
            model.migrate(db);
            if (prev != null) {
                addMissingColumnsIfSupported(db, model, parseColumnsJson(prev.columnsJson()));
            }

            String version = String.format("%04d_%s_%s", nextSeq++, sanitizeIdentifier(table), checksum.substring(0, 8));
            String now = Instant.now().toString();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("version", version);
            row.put("batch", nextBatch);
            row.put("model_name", model.getName());
            row.put("table_name", table);
            row.put("checksum", checksum);
            row.put("columns_json", colsJson);
            row.put("applied_at", now);
            db.query().table(MIGRATIONS_TABLE).insert(row).run();

            migrated.add(table);
            versions.add(version);
            latestByTable.put(table, new AppliedMigration(0L, version, nextBatch, model.getName(), table, checksum, colsJson, now));
        }

        return new UpReport(migrated.isEmpty() ? maxBatch : nextBatch, migrated, skipped, versions);
    }

    /** Computes current migration status (APPLIED / PENDING / MODIFIED) for each model. */
    public static List<ModelMigrationStatus> status(List<_AloftModel> models, Db db) {
        ensureMigrationsTable(db);
        Map<String, AppliedMigration> latestByTable = new LinkedHashMap<>();
        for (AppliedMigration m : listApplied(db)) {
            latestByTable.put(m.tableName(), m);
        }

        List<ModelMigrationStatus> out = new ArrayList<>();
        for (_AloftModel model : models) {
            if (model == null) continue;
            String table = model.getTableName();
            String currentChecksum = computeSchemaChecksum(model);
            AppliedMigration prev = latestByTable.get(table);
            if (prev == null) {
                out.add(new ModelMigrationStatus(
                        model.getName(), table, StatusState.PENDING, null, 0, currentChecksum, null, null));
            } else if (currentChecksum.equals(prev.checksum())) {
                out.add(new ModelMigrationStatus(
                        model.getName(), table, StatusState.APPLIED, prev.version(), prev.batch(),
                        currentChecksum, prev.checksum(), prev.appliedAt()));
            } else {
                out.add(new ModelMigrationStatus(
                        model.getName(), table, StatusState.MODIFIED, prev.version(), prev.batch(),
                        currentChecksum, prev.checksum(), prev.appliedAt()));
            }
        }
        return out;
    }

    /**
     * Rolls back the last {@code steps} migration batches in reverse order, dropping tables
     * that were introduced in the reverted batches and removing their tracking records.
     */
    public static RollbackReport rollback(Db db, int steps) {
        ensureMigrationsTable(db);
        int safeSteps = Math.max(1, steps);
        List<AppliedMigration> all = listApplied(db);
        if (all.isEmpty()) {
            return new RollbackReport(List.of(), List.of(), List.of());
        }

        // Collect distinct batch numbers descending
        List<Integer> batchesDesc = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0; i--) {
            int b = all.get(i).batch();
            if (!batchesDesc.contains(b)) batchesDesc.add(b);
        }
        batchesDesc.sort(Collections.reverseOrder());

        Set<Integer> targetBatches = new LinkedHashSet<>();
        for (int i = 0; i < Math.min(safeSteps, batchesDesc.size()); i++) {
            targetBatches.add(batchesDesc.get(i));
        }

        // Tables still referenced by older retained batches must NOT be dropped
        Set<String> retainedTables = new LinkedHashSet<>();
        List<AppliedMigration> toRevert = new ArrayList<>();
        for (AppliedMigration m : all) {
            if (targetBatches.contains(m.batch())) {
                toRevert.add(m);
            } else {
                retainedTables.add(m.tableName());
            }
        }
        Collections.reverse(toRevert);

        List<String> droppedTables = new ArrayList<>();
        List<String> revertedVersions = new ArrayList<>();
        for (AppliedMigration m : toRevert) {
            if (!retainedTables.contains(m.tableName())) {
                dropTableIfExists(db, m.tableName());
                if (!droppedTables.contains(m.tableName())) {
                    droppedTables.add(m.tableName());
                }
            }
            db.query().table(MIGRATIONS_TABLE).where("id", "=", m.id()).delete();
            revertedVersions.add(m.version());
        }

        return new RollbackReport(new ArrayList<>(targetBatches), droppedTables, revertedVersions);
    }

    /** Computes a deterministic SHA-256 checksum of a model's table schema. */
    public static String computeSchemaChecksum(_AloftModel model) {
        StringBuilder sig = new StringBuilder();
        sig.append(model.getTableName()).append('|')
                .append(model.getPrimaryKey()).append('|')
                .append(model.isAutoIncrementing()).append('|')
                .append(model.usesTimestamps()).append('|')
                .append(model.usesSoftDeletes()).append('|');
        for (String col : model.getAllColumnNames()) {
            AloftModelField f = model.getField(col);
            sig.append(col).append(':');
            if (f != null) {
                sig.append(f.getSqlType()).append(':')
                        .append(f.isNullable()).append(':')
                        .append(f.isUnique()).append(':')
                        .append(f.isPrimaryKey());
            } else {
                sig.append("meta");
            }
            sig.append(';');
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(sig.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(sig.toString().hashCode());
        }
    }

    private static void addMissingColumnsIfSupported(Db db, _AloftModel model, Set<String> oldCols) {
        Connection jdbc = unwrapJdbcConnection(db);
        if (jdbc == null) return;
        String safeTable = sanitizeIdentifier(model.getTableName());
        for (String col : model.getAllColumnNames()) {
            if (oldCols.contains(col)) continue;
            AloftModelField f = model.getField(col);
            String sqlType = (f != null && f.getSqlType() != null && !f.getSqlType().isBlank())
                    ? f.getSqlType()
                    : "varchar(255)";
            String safeCol = sanitizeIdentifier(col);
            try (Statement st = jdbc.createStatement()) {
                st.execute("ALTER TABLE \"" + safeTable + "\" ADD COLUMN \"" + safeCol + "\" " + sqlType);
            } catch (Exception ignored) {
                // Column may already exist in database; ignore cleanly
            }
        }
    }

    private static void dropTableIfExists(Db db, String tableName) {
        Connection jdbc = unwrapJdbcConnection(db);
        if (jdbc == null) {
            throw new IllegalStateException("Cannot drop table '" + tableName + "': underlying JDBC connection unavailable.");
        }
        String safeTable = sanitizeIdentifier(tableName);
        try (Statement st = jdbc.createStatement()) {
            st.execute("DROP TABLE IF EXISTS \"" + safeTable + "\"");
        } catch (Exception e) {
            throw new RuntimeException("Failed to drop table '" + safeTable + "': " + e.getMessage(), e);
        }
    }

    private static Connection unwrapJdbcConnection(Db db) {
        if (db == null) return null;
        try {
            DbDriver driver = db.getRawDriver();
            if (driver == null) return null;
            DbConnection conn = driver.conn();
            if (conn == null) return null;
            Object raw = conn.getConn();
            if (raw instanceof Connection c) return c;
        } catch (Exception ignored) { }
        return null;
    }

    private static String sanitizeIdentifier(String raw) {
        if (raw == null || raw.isBlank()) return "unknown";
        return raw.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static String encodeColumnsJson(String[] cols) {
        StringBuilder sb = new StringBuilder("[");
        if (cols != null) {
            for (int i = 0; i < cols.length; i++) {
                if (i > 0) sb.append(',');
                sb.append('"').append(cols[i].replace("\"", "")).append('"');
            }
        }
        sb.append(']');
        return sb.toString();
    }

    private static Set<String> parseColumnsJson(String json) {
        Set<String> out = new LinkedHashSet<>();
        if (json == null || json.isBlank()) return out;
        String inner = json.trim();
        if (inner.startsWith("[")) inner = inner.substring(1);
        if (inner.endsWith("]")) inner = inner.substring(0, inner.length() - 1);
        for (String part : inner.split(",")) {
            String cleaned = part.trim().replace("\"", "");
            if (!cleaned.isEmpty()) out.add(cleaned);
        }
        return out;
    }

    private static Object recordVal(Record r, String col) {
        if (r == null || col == null) return null;
        try {
            Object[][] pairs = r.toArray();
            if (pairs == null) return null;
            for (Object[] pair : pairs) {
                if (pair != null && pair.length >= 2 && pair[0] != null) {
                    String k = String.valueOf(pair[0]).trim().replace("`", "").replace("\"", "");
                    int dot = k.lastIndexOf('.');
                    if (dot >= 0) k = k.substring(dot + 1);
                    if (col.equalsIgnoreCase(k)) return pair[1];
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static long asLong(Object v) {
        if (v instanceof Number n) return n.longValue();
        if (v != null) {
            try { return Long.parseLong(String.valueOf(v).trim()); } catch (NumberFormatException ignored) { }
        }
        return 0L;
    }

    private static String asStr(Object v) {
        return v == null ? "" : String.valueOf(v);
    }
}
