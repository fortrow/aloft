package io.extendedweb.aloft.lib;

import com.fortrow.jflux.crypto.Rand;
import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.TableSchema;
import io.extendedweb.aloft.lib.lang.base.AloftId;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.t.FieldT;
import io.extendedweb.aloft.lib.lang.types.t.ModelT;
import io.extendedweb.aloft.lib.model.AloftModelCollection;
import io.extendedweb.aloft.lib.model.AloftModelField;
import io.extendedweb.aloft.lib.model.AloftModelObject;
import io.extendedweb.aloft.lib.model.AloftModelQuery;
import io.extendedweb.aloft.lib.model.AloftModelRelation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Laravel Eloquent-inspired runtime model definition backed by JFlux 1.2.1 {@link Db}.
 * Supports table inference, migrations via {@link TableSchema}, mass-assignment protection
 * ({@code fillable}/{@code guarded}), {@code hidden} attributes, automatic {@code timestamps},
 * {@code softDeletes}, relationships, and fluent Eloquent CRUD queries.
 */
public class _AloftModel {

    private final String name;
    private String tableName;
    private String primaryKey = "id";
    private boolean autoIncrementing = true;
    private String connectionName = "default";
    private boolean timestamps = true;
    private boolean softDeletes = false;

    private final ArrayList<AloftModelField> fields = new ArrayList<>();
    private final LinkedHashMap<String, AloftModelField> fieldsByName = new LinkedHashMap<>();
    private final LinkedHashMap<String, AloftModelField> fieldsByColumn = new LinkedHashMap<>();

    private final LinkedHashSet<String> fillable = new LinkedHashSet<>();
    private final LinkedHashSet<String> guarded = new LinkedHashSet<>();
    private final LinkedHashSet<String> hidden = new LinkedHashSet<>();
    private final LinkedHashSet<String> staticFields = new LinkedHashSet<>();
    private final LinkedHashMap<String, AloftModelRelation> relations = new LinkedHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong staticRevision = new java.util.concurrent.atomic.AtomicLong(1L);
    private final java.util.concurrent.CopyOnWriteArrayList<StaticChangeCallback> staticChangeCallbacks = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.concurrent.ConcurrentHashMap<String, Object> lastStaticValues = new java.util.concurrent.ConcurrentHashMap<>();

    private static final ThreadLocal<List<StaticChangeEvent>> ACTIVE_STATIC_EVENTS = new ThreadLocal<>();

    @FunctionalInterface
    public interface StaticChangeCallback {
        void onStaticChanged(StaticChangeEvent event);
    }

    public record StaticChangeEvent(
            String modelName,
            String fieldName,
            String columnName,
            Object recordId,
            Object oldValue,
            Object newValue,
            long revision
    ) {
        public String key() {
            return modelName + "." + fieldName;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("model", modelName);
            m.put("field", fieldName);
            m.put("key", key());
            if (recordId != null) m.put("recordId", recordId);
            if (oldValue != null) m.put("previous", oldValue);
            m.put("value", newValue);
            m.put("version", revision);
            return m;
        }
    }

    public static void beginStaticChangeCapture() {
        ACTIVE_STATIC_EVENTS.set(new ArrayList<>());
    }

    public static List<StaticChangeEvent> endStaticChangeCapture() {
        List<StaticChangeEvent> list = ACTIVE_STATIC_EVENTS.get();
        ACTIVE_STATIC_EVENTS.remove();
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    private Db db;

    public _AloftModel(String name) {
        this(name, "default");
    }

    public _AloftModel(String name, String connectionName) {
        this.name = name;
        this.connectionName = (connectionName == null || connectionName.isBlank()) ? "default" : connectionName;
        this.tableName = inferTableName(name);
        this.guarded.add("id");
    }

    public static String inferTableName(String modelName) {
        if (modelName == null || modelName.isBlank()) return "models";
        String snake = AloftModelField.toSnakeCase(modelName);
        if (snake.endsWith("y") && snake.length() > 1 && "aeiou".indexOf(snake.charAt(snake.length() - 2)) < 0) {
            return snake.substring(0, snake.length() - 1) + "ies";
        }
        if (snake.endsWith("s") || snake.endsWith("x") || snake.endsWith("z") || snake.endsWith("ch") || snake.endsWith("sh")) {
            return snake + "es";
        }
        return snake + "s";
    }

    // ------------------------------------------------------------------------
    // Schema & configuration
    // ------------------------------------------------------------------------

    public String getName() { return name; }
    public String getTableName() { return tableName; }
    public _AloftModel setTableName(String tableName) {
        if (tableName != null && !tableName.isBlank()) this.tableName = tableName.trim();
        return this;
    }

    public String getPrimaryKey() { return primaryKey; }
    public _AloftModel setPrimaryKey(String primaryKey) {
        if (primaryKey != null && !primaryKey.isBlank()) {
            this.primaryKey = primaryKey.trim();
        }
        return this;
    }

    public boolean isAutoIncrementing() { return autoIncrementing; }
    public _AloftModel setAutoIncrementing(boolean autoIncrementing) {
        this.autoIncrementing = autoIncrementing;
        return this;
    }

    public String getConnectionName() { return connectionName; }
    public _AloftModel setConnectionName(String connectionName) {
        if (connectionName != null && !connectionName.isBlank()) this.connectionName = connectionName.trim();
        return this;
    }

    public boolean usesTimestamps() { return timestamps; }
    public _AloftModel setTimestamps(boolean timestamps) {
        this.timestamps = timestamps;
        return this;
    }

    public boolean usesSoftDeletes() { return softDeletes; }
    public _AloftModel setSoftDeletes(boolean softDeletes) {
        this.softDeletes = softDeletes;
        return this;
    }

    public Db getDb() { return db; }
    public _AloftModel on(Db db) {
        this.db = db;
        return this;
    }

    public _AloftModel addField(AloftModelField field) {
        if (field == null) return this;
        this.fields.add(field);
        this.fieldsByName.put(field.getName(), field);
        this.fieldsByColumn.put(field.getColumnName(), field);
        if (field.isHidden()) {
            this.hidden.add(field.getColumnName());
            this.hidden.add(field.getName());
        }
        if (field.isStatic() && !field.isHidden()) {
            this.staticFields.add(field.getName());
        }
        if (field.isPrimaryKey()) {
            this.primaryKey = field.getColumnName();
            this.autoIncrementing = field.isAutoIncrement();
        }
        return this;
    }

    public Set<String> getStaticFields() {
        return Collections.unmodifiableSet(staticFields);
    }

    public boolean isStaticField(String nameOrColumn) {
        if (nameOrColumn == null) return false;
        if (staticFields.contains(nameOrColumn)) return true;
        AloftModelField f = getField(nameOrColumn);
        return f != null && f.isStatic() && !f.isHidden();
    }

    /**
     * Extracts all non-hidden static ({@code ::var}) field values from a model record
     * for one-time session caching on the client.
     */
    public Map<String, Object> extractStaticValues(AloftModelObject record) {
        if (record == null || staticFields.isEmpty()) return Collections.emptyMap();
        Map<String, Object> out = new LinkedHashMap<>();
        for (String fieldName : staticFields) {
            if (hidden.contains(fieldName)) continue;
            Object val = record.get(fieldName);
            if (val != null) {
                out.put(this.name + "." + fieldName, val);
                out.put(fieldName, val);
            }
        }
        return out;
    }

    public long getStaticRevision() {
        return staticRevision.get();
    }

    public Map<String, Object> getLastStaticValues() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(lastStaticValues));
    }

    /**
     * Registers a callback invoked whenever any static ({@code ::var}) field on this model is updated.
     */
    public _AloftModel onStaticChange(StaticChangeCallback callback) {
        if (callback != null) staticChangeCallbacks.add(callback);
        return this;
    }

    /**
     * Registers a callback invoked whenever the named static ({@code ::var}) field on this model is updated.
     */
    public _AloftModel onStaticChange(String fieldName, StaticChangeCallback callback) {
        if (fieldName == null || callback == null) return this;
        String targetCol = resolveColumnName(fieldName);
        staticChangeCallbacks.add(event -> {
            if (fieldName.equals(event.fieldName()) || targetCol.equals(event.columnName())) {
                callback.onStaticChanged(event);
            }
        });
        return this;
    }

    /**
     * Fires static-field update callbacks, bumps this model's static revision, and records
     * the event in the active request capture buffer (if any) so clients invalidate and update
     * their session cache immediately.
     */
    public void notifyStaticFieldChanged(String fieldOrColumn, Object recordId, Object oldValue, Object newValue) {
        if (fieldOrColumn == null) return;
        AloftModelField field = getField(fieldOrColumn);
        if (field == null || !field.isStatic() || field.isHidden()) return;
        if (java.util.Objects.equals(oldValue, newValue) && oldValue != null) return;

        long rev = staticRevision.incrementAndGet();
        if (newValue != null) {
            lastStaticValues.put(this.name + "." + field.getName(), newValue);
            lastStaticValues.put(field.getName(), newValue);
        } else {
            lastStaticValues.remove(this.name + "." + field.getName());
            lastStaticValues.remove(field.getName());
        }

        StaticChangeEvent event = new StaticChangeEvent(
                this.name,
                field.getName(),
                field.getColumnName(),
                recordId,
                oldValue,
                newValue,
                rev
        );

        List<StaticChangeEvent> active = ACTIVE_STATIC_EVENTS.get();
        if (active != null) {
            active.add(event);
        }

        for (StaticChangeCallback cb : staticChangeCallbacks) {
            try {
                cb.onStaticChanged(event);
            } catch (Exception ignored) { }
        }
    }

    public ArrayList<AloftModelField> getFields() {
        return fields;
    }

    public AloftModelField getField(String nameOrColumn) {
        if (nameOrColumn == null) return null;
        AloftModelField f = fieldsByName.get(nameOrColumn);
        if (f != null) return f;
        return fieldsByColumn.get(nameOrColumn);
    }

    public String resolveColumnName(String fieldOrColumn) {
        if (fieldOrColumn == null) return null;
        AloftModelField f = fieldsByName.get(fieldOrColumn);
        if (f != null) return f.getColumnName();
        AloftModelField byCol = fieldsByColumn.get(fieldOrColumn);
        if (byCol != null) return byCol.getColumnName();
        return fieldOrColumn;
    }

    public _AloftModel setFillable(Collection<String> cols) {
        this.fillable.clear();
        if (cols != null) {
            for (String c : cols) {
                if (c != null && !c.isBlank()) {
                    this.fillable.add(c.trim());
                    this.fillable.add(resolveColumnName(c.trim()));
                }
            }
        }
        return this;
    }

    public Set<String> getFillable() {
        return Collections.unmodifiableSet(fillable);
    }

    public _AloftModel setGuarded(Collection<String> cols) {
        this.guarded.clear();
        if (cols != null) {
            for (String c : cols) {
                if (c != null && !c.isBlank()) {
                    this.guarded.add(c.trim());
                    this.guarded.add(resolveColumnName(c.trim()));
                }
            }
        }
        return this;
    }

    public Set<String> getGuarded() {
        return Collections.unmodifiableSet(guarded);
    }

    public boolean isFillable(String attr) {
        if (attr == null || attr.isBlank()) return false;
        String col = resolveColumnName(attr);
        if (!fillable.isEmpty()) {
            return fillable.contains(attr) || fillable.contains(col);
        }
        if (guarded.contains("*")) return false;
        return !guarded.contains(attr) && !guarded.contains(col);
    }

    public _AloftModel setHidden(Collection<String> cols) {
        if (cols != null) {
            for (String c : cols) {
                if (c != null && !c.isBlank()) {
                    this.hidden.add(c.trim());
                    this.hidden.add(resolveColumnName(c.trim()));
                }
            }
        }
        return this;
    }

    public Set<String> getHidden() {
        return Collections.unmodifiableSet(hidden);
    }

    public boolean isHidden(String attr) {
        if (attr == null) return false;
        return hidden.contains(attr) || hidden.contains(resolveColumnName(attr));
    }

    public _AloftModel addRelation(AloftModelRelation relation) {
        if (relation != null) {
            this.relations.put(relation.getName(), relation);
        }
        return this;
    }

    public Map<String, AloftModelRelation> getRelations() {
        return Collections.unmodifiableMap(relations);
    }

    public AloftModelRelation getRelation(String name) {
        return relations.get(name);
    }

    public String getModelId() {
        return Rand.letter(this.name + "_" + this.connectionName) + AloftId.casified(this.name + "_" + this.connectionName);
    }

    // ------------------------------------------------------------------------
    // JFlux 1.2.1 TableSchema generation & migration
    // ------------------------------------------------------------------------

    public TableSchema[] buildTableSchema() {
        ArrayList<TableSchema> cols = new ArrayList<>();
        boolean hasPk = false;
        boolean hasCreatedAt = false;
        boolean hasUpdatedAt = false;
        boolean hasDeletedAt = false;

        for (AloftModelField f : fields) {
            if (f.getColumnName().equals(primaryKey) || f.isPrimaryKey()) hasPk = true;
            if ("created_at".equals(f.getColumnName())) hasCreatedAt = true;
            if ("updated_at".equals(f.getColumnName())) hasUpdatedAt = true;
            if ("deleted_at".equals(f.getColumnName())) hasDeletedAt = true;
        }

        if (!hasPk) {
            if (autoIncrementing) {
                cols.add(new TableSchema(primaryKey, "integer", true, true, null));
            } else {
                cols.add(new TableSchema(primaryKey, "varchar(40)", false, true, null));
            }
        }

        for (AloftModelField f : fields) {
            cols.add(f.toTableSchema());
        }

        if (timestamps) {
            if (!hasCreatedAt) cols.add(TableSchema.col("created_at", "varchar(32)", true));
            if (!hasUpdatedAt) cols.add(TableSchema.col("updated_at", "varchar(32)", true));
        }
        if (softDeletes && !hasDeletedAt) {
            cols.add(TableSchema.col("deleted_at", "varchar(32)", true));
        }
        return cols.toArray(new TableSchema[0]);
    }

    public String[] getAllColumnNames() {
        TableSchema[] schema = buildTableSchema();
        String[] names = new String[schema.length];
        for (int i = 0; i < schema.length; i++) {
            names[i] = schema[i].getCol();
        }
        return names;
    }

    public void migrate() {
        migrate(this.db);
    }

    public void migrate(Db targetDb) {
        if (targetDb == null) {
            throw new IllegalStateException("Cannot migrate model '" + name + "': no JFlux Db connection provided.");
        }
        this.db = targetDb;
        targetDb.query().createTable(tableName, buildTableSchema()).run();
    }

    public void migrate(String dbName) {
        if (this.db != null) {
            migrate(this.db);
        }
    }

    // ------------------------------------------------------------------------
    // Laravel Eloquent-style CRUD facade methods
    // ------------------------------------------------------------------------

    public AloftModelQuery query() {
        return new AloftModelQuery(this, this.db);
    }

    public AloftModelQuery query(Db targetDb) {
        return new AloftModelQuery(this, targetDb);
    }

    public AloftModelCollection all() {
        return query().get();
    }

    public AloftModelObject find(Object id) {
        return query().find(id);
    }

    public AloftModelObject findOrFail(Object id) {
        return query().findOrFail(id);
    }

    public AloftModelQuery where(String col, Object val) {
        return query().where(col, val);
    }

    public AloftModelQuery where(String col, String op, Object val) {
        return query().where(col, op, val);
    }

    public AloftModelQuery withTrashed() {
        return query().withTrashed();
    }

    public AloftModelQuery onlyTrashed() {
        return query().onlyTrashed();
    }

    public AloftModelObject newInstance() {
        return new AloftModelObject(this, this.db);
    }

    public AloftModelObject newInstance(Map<String, Object> attrs) {
        return new AloftModelObject(this, this.db).fill(attrs);
    }

    public AloftModelObject create(Map<String, Object> attrs) {
        return query().create(attrs);
    }

    public AloftModelObject update(Object id, Map<String, Object> attrs) {
        AloftModelObject obj = findOrFail(id);
        return obj.update(attrs);
    }

    public void destroy(Object id) {
        AloftModelObject obj = find(id);
        if (obj != null) obj.delete();
    }

    public long count() {
        return query().count();
    }

    public boolean exists(Object id) {
        return find(id) != null;
    }

    // ------------------------------------------------------------------------
    // Legacy compatibility hooks
    // ------------------------------------------------------------------------

    protected HashMap<String, T> fields() {
        HashMap<String, T> map = new HashMap<>();
        for (AloftModelField f : fields) {
            if (f.getType() != null) map.put(f.getName(), f.getType());
        }
        return map;
    }

    protected void query(AloftModelQuery query) {
        if (query != null) query.get();
    }

    protected AloftModelCollection getQuery(AloftModelQuery query) {
        return query != null ? query.get() : new AloftModelCollection();
    }

    public void change(AloftModelQuery query) { query(query); }
    public AloftModelCollection retrieve(AloftModelQuery query) { return getQuery(query); }

    public FieldT[] only(String... names) {
        if (names == null) return new FieldT[0];
        ModelT modelT = new ModelT(this.name, fields());
        FieldT[] arr = new FieldT[names.length];
        for (int i = 0; i < names.length; i++) {
            AloftModelField f = getField(names[i]);
            if (f != null) {
                arr[i] = f.getField() != null ? f.getField() : new FieldT(modelT, f.getName(), f.getType());
            }
        }
        return arr;
    }
}
