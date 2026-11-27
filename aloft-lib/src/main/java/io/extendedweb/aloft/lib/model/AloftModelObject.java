package io.extendedweb.aloft.lib.model;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.QueryResults;
import com.fortrow.jflux.db.supporting.sql.Record;
import io.extendedweb.aloft.lib._AloftModel;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a single persisted or in-memory Eloquent model record backed by JFlux 1.2.1 {@link Db}.
 * Supports mass-assignment guards (fillable/guarded), hidden attribute serialization, dirty tracking,
 * automatic timestamps, and soft deletes.
 */
public class AloftModelObject {

    private final _AloftModel model;
    private Db db;
    private final LinkedHashMap<String, Object> attributes = new LinkedHashMap<>();
    private final LinkedHashMap<String, Object> original = new LinkedHashMap<>();
    private boolean exists = false;

    public AloftModelObject() {
        this.model = null;
    }

    public AloftModelObject(_AloftModel model, Db db) {
        this.model = model;
        this.db = db != null ? db : (model != null ? model.getDb() : null);
    }

    public static AloftModelObject fromRecord(_AloftModel model, Db db, Record record) {
        AloftModelObject obj = new AloftModelObject(model, db);
        if (record != null) {
            Object[][] pairs = record.toArray();
            if (pairs != null) {
                for (Object[] pair : pairs) {
                    if (pair != null && pair.length >= 2 && pair[0] != null) {
                        String col = normalizeColumnKey(String.valueOf(pair[0]));
                        obj.attributes.put(col, pair[1]);
                        obj.original.put(col, pair[1]);
                    }
                }
            }
            obj.exists = true;
        }
        return obj;
    }

    private static String normalizeColumnKey(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replace("`", "").replace("\"", "");
        int dot = cleaned.lastIndexOf('.');
        return dot >= 0 ? cleaned.substring(dot + 1) : cleaned;
    }

    public _AloftModel getModel() {
        return model;
    }

    public AloftModelObject on(Db db) {
        this.db = db;
        return this;
    }

    public boolean exists() {
        return exists;
    }

    public boolean isTrashed() {
        Object deletedAt = attributes.get("deleted_at");
        return deletedAt != null && !String.valueOf(deletedAt).isBlank();
    }

    public Object getKey() {
        String pk = model != null ? model.getPrimaryKey() : "id";
        return attributes.get(pk);
    }

    public Object get(String key) {
        if (key == null) return null;
        if (attributes.containsKey(key)) return attributes.get(key);
        if (model != null) {
            String resolved = model.resolveColumnName(key);
            if (attributes.containsKey(resolved)) return attributes.get(resolved);
        }
        String snake = AloftModelField.toSnakeCase(key);
        return attributes.get(snake);
    }

    public String getString(String key) {
        Object v = get(key);
        return v == null ? null : String.valueOf(v);
    }

    public Integer getInt(String key) {
        Object v = get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        return Integer.parseInt(String.valueOf(v));
    }

    public Long getLong(String key) {
        Object v = get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        return Long.parseLong(String.valueOf(v));
    }

    public Double getDouble(String key) {
        Object v = get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        return Double.parseDouble(String.valueOf(v));
    }

    public Boolean getBoolean(String key) {
        Object v = get(key);
        if (v == null) return null;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        String s = String.valueOf(v).trim().toLowerCase();
        return "true".equals(s) || "1".equals(s);
    }

    public AloftModelObject set(String key, Object value) {
        if (key == null || key.isBlank()) return this;
        String col = model != null ? model.resolveColumnName(key) : key;
        attributes.put(col, normalizeForStorage(col, value));
        return this;
    }

    /**
     * Laravel-style mass assignment respecting {@code fillable} and {@code guarded}.
     */
    public AloftModelObject fill(Map<String, Object> values) {
        if (values == null) return this;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String col = model != null ? model.resolveColumnName(entry.getKey()) : entry.getKey();
            if (model == null || model.isFillable(entry.getKey()) || model.isFillable(col)) {
                attributes.put(col, normalizeForStorage(col, entry.getValue()));
            }
        }
        return this;
    }

    /**
     * Unchecked mass assignment bypassing fillable/guarded.
     */
    public AloftModelObject forceFill(Map<String, Object> values) {
        if (values == null) return this;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            set(entry.getKey(), entry.getValue());
        }
        return this;
    }

    public Map<String, Object> getDirty() {
        LinkedHashMap<String, Object> dirty = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            String k = entry.getKey();
            if (!original.containsKey(k) || !Objects.equals(original.get(k), entry.getValue())) {
                dirty.put(k, entry.getValue());
            }
        }
        return dirty;
    }

    public boolean isDirty() {
        return !getDirty().isEmpty();
    }

    public boolean isDirty(String key) {
        String col = model != null ? model.resolveColumnName(key) : key;
        return getDirty().containsKey(col);
    }

    public boolean isClean() {
        return !isDirty();
    }

    public AloftModelObject save() {
        return save(resolveDb());
    }

    public AloftModelObject save(Db targetDb) {
        if (model == null) throw new IllegalStateException("AloftModelObject is not bound to a model schema.");
        if (targetDb == null) throw new IllegalStateException("No JFlux Db connection bound to model '" + model.getName() + "'.");
        this.db = targetDb;

        String table = model.getTableName();
        String pk = model.getPrimaryKey();
        String now = Instant.now().toString();

        if (!exists) {
            // Apply field defaults for unset columns
            for (AloftModelField field : model.getFields()) {
                if (!attributes.containsKey(field.getColumnName()) && field.getDefaultValue() != null) {
                    attributes.put(field.getColumnName(), normalizeForStorage(field.getColumnName(), field.getDefaultValue()));
                }
            }
            // Validate required fields
            for (AloftModelField field : model.getFields()) {
                if (field.isRequired() && !field.isAutoIncrement()) {
                    Object val = attributes.get(field.getColumnName());
                    if (val == null || (val instanceof String s && s.isBlank())) {
                        throw new IllegalArgumentException("Required field '" + field.getName() + "' is missing on model '" + model.getName() + "'.");
                    }
                }
            }
            // Generate UUID if string primary key is unset
            if (!model.isAutoIncrementing() && attributes.get(pk) == null) {
                attributes.put(pk, UUID.randomUUID().toString());
            }
            if (model.usesTimestamps()) {
                attributes.putIfAbsent("created_at", now);
                attributes.put("updated_at", now);
            }

            LinkedHashMap<String, Object> insertPayload = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : attributes.entrySet()) {
                if (model.isAutoIncrementing() && pk.equals(e.getKey()) && e.getValue() == null) continue;
                insertPayload.put(e.getKey(), e.getValue());
            }

            targetDb.query().table(table).insert(insertPayload).run();

            if (model.isAutoIncrementing() && attributes.get(pk) == null) {
                Object generatedId = fetchLatestRowId(targetDb, table, pk);
                if (generatedId != null) {
                    attributes.put(pk, generatedId);
                }
            }

            exists = true;
            syncOriginal();
            return this;
        }

        // Update existing record
        Map<String, Object> dirty = getDirty();
        if (dirty.isEmpty()) return this;
        Object pkVal = getKey();
        if (pkVal == null) {
            throw new IllegalStateException("Cannot update model '" + model.getName() + "' without primary key '" + pk + "'.");
        }
        if (model.usesTimestamps()) {
            dirty.put("updated_at", now);
            attributes.put("updated_at", now);
        }
        dirty.remove(pk);
        if (!dirty.isEmpty()) {
            targetDb.query().table(table).update(dirty).where(pk, "=", pkVal).run();
            for (Map.Entry<String, Object> changed : dirty.entrySet()) {
                if (model.isStaticField(changed.getKey())) {
                    model.notifyStaticFieldChanged(changed.getKey(), pkVal, original.get(changed.getKey()), changed.getValue());
                }
            }
        }
        syncOriginal();
        return this;
    }

    public AloftModelObject update(Map<String, Object> values) {
        return update(resolveDb(), values);
    }

    public AloftModelObject update(Db targetDb, Map<String, Object> values) {
        fill(values);
        return save(targetDb);
    }

    public void delete() {
        delete(resolveDb());
    }

    public void delete(Db targetDb) {
        if (model == null || !exists) return;
        if (targetDb == null) throw new IllegalStateException("No JFlux Db connection bound to model '" + model.getName() + "'.");
        Object pkVal = getKey();
        if (pkVal == null) return;

        if (model.usesSoftDeletes()) {
            String now = Instant.now().toString();
            LinkedHashMap<String, Object> patch = new LinkedHashMap<>();
            patch.put("deleted_at", now);
            if (model.usesTimestamps()) patch.put("updated_at", now);
            targetDb.query().table(model.getTableName()).update(patch).where(model.getPrimaryKey(), "=", pkVal).run();
            attributes.put("deleted_at", now);
            if (model.usesTimestamps()) attributes.put("updated_at", now);
            syncOriginal();
        } else {
            forceDelete(targetDb);
        }
    }

    public void forceDelete() {
        forceDelete(resolveDb());
    }

    public void forceDelete(Db targetDb) {
        if (model == null || !exists) return;
        if (targetDb == null) throw new IllegalStateException("No JFlux Db connection bound to model '" + model.getName() + "'.");
        Object pkVal = getKey();
        if (pkVal == null) return;
        targetDb.query().table(model.getTableName()).where(model.getPrimaryKey(), "=", pkVal).delete();
        exists = false;
    }

    public AloftModelObject restore() {
        return restore(resolveDb());
    }

    public AloftModelObject restore(Db targetDb) {
        if (model == null || !model.usesSoftDeletes()) return this;
        if (targetDb == null) throw new IllegalStateException("No JFlux Db connection bound to model '" + model.getName() + "'.");
        Object pkVal = getKey();
        if (pkVal == null) return this;
        String now = Instant.now().toString();
        LinkedHashMap<String, Object> patch = new LinkedHashMap<>();
        patch.put("deleted_at", null);
        if (model.usesTimestamps()) patch.put("updated_at", now);
        targetDb.query().table(model.getTableName()).update(patch).where(model.getPrimaryKey(), "=", pkVal).run();
        attributes.put("deleted_at", null);
        if (model.usesTimestamps()) attributes.put("updated_at", now);
        syncOriginal();
        return this;
    }

    public AloftModelObject refresh() {
        return refresh(resolveDb());
    }

    public AloftModelObject refresh(Db targetDb) {
        if (model == null || getKey() == null) return this;
        AloftModelObject fresh = model.query(targetDb).withTrashed().find(getKey());
        if (fresh != null) {
            this.attributes.clear();
            this.attributes.putAll(fresh.attributes);
            this.exists = true;
            syncOriginal();
        }
        return this;
    }

    /**
     * Public map representation automatically hiding fields marked hidden/private.
     */
    public Map<String, Object> toMap() {
        LinkedHashMap<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            if (model != null && model.isHidden(entry.getKey())) continue;
            out.put(entry.getKey(), entry.getValue());
        }
        return out;
    }

    public Map<String, Object> toRawMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    public String toJson() {
        return mapToJson(toMap());
    }

    public static String mapToJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(escapeJson(entry.getKey())).append("\":");
            sb.append(valueToJson(entry.getValue()));
        }
        sb.append("}");
        return sb.toString();
    }

    public static String valueToJson(Object value) {
        if (value == null) return "null";
        if (value instanceof Boolean || value instanceof Number) return String.valueOf(value);
        if (value instanceof Map<?, ?> m) {
            LinkedHashMap<String, Object> cast = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) cast.put(String.valueOf(e.getKey()), e.getValue());
            return mapToJson(cast);
        }
        if (value instanceof Iterable<?> it) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : it) {
                if (!first) sb.append(",");
                first = false;
                sb.append(valueToJson(item));
            }
            sb.append("]");
            return sb.toString();
        }
        return "\"" + escapeJson(String.valueOf(value)) + "\"";
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private Object normalizeForStorage(String col, Object value) {
        if (value instanceof Boolean b) {
            return b ? 1 : 0;
        }
        return value;
    }

    private Object fetchLatestRowId(Db targetDb, String table, String pk) {
        try {
            QueryResults res = targetDb.query()
                    .table(table)
                    .select(pk)
                    .orderBy(pk, com.fortrow.jflux.db.supporting.sql.OrderBy.DESC)
                    .limit(1)
                    .get();
            if (res != null && res.size() > 0) {
                Record r = res.getList().get(0);
                Object v = r.val(pk);
                if (v != null) return v;
                return r.val(0);
            }
        } catch (Exception ignored) { }
        return null;
    }

    private void syncOriginal() {
        original.clear();
        original.putAll(attributes);
    }

    private Db resolveDb() {
        return db != null ? db : (model != null ? model.getDb() : null);
    }

    @Override
    public String toString() {
        return (model != null ? model.getName() : "Model") + toMap();
    }
}
