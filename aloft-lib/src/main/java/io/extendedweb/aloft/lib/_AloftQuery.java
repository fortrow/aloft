package io.extendedweb.aloft.lib;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.QueryResults;
import com.fortrow.jflux.db.supporting.SqlQuery;
import com.fortrow.jflux.db.supporting.sql.Join;
import com.fortrow.jflux.db.supporting.sql.JoinTypes;
import com.fortrow.jflux.db.supporting.sql.OrderBy;
import com.fortrow.jflux.db.supporting.sql.Record;
import io.extendedweb.aloft.lib.model.AloftModelCollection;
import io.extendedweb.aloft.lib.model.AloftModelObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reusable, parameterized Aloft query plan backed by JFlux 1.2.1 {@link SqlQuery}.
 * Can represent either a standalone named {@code query} class (callable by function name)
 * or an inline functional {@code query(...) { ... }} expression.
 */
public class _AloftQuery {

    public enum Action {
        SELECT,
        INSERT,
        UPDATE,
        DELETE,
        COUNT
    }

    public static class ParamRef {
        private final String name;
        public ParamRef(String name) { this.name = name; }
        public String getName() { return name; }
        @Override public String toString() { return ":" + name; }
    }

    public static class ParamDef {
        private final String name;
        private final String type;
        private final Object defaultValue;

        public ParamDef(String name, String type, Object defaultValue) {
            this.name = name;
            this.type = type;
            this.defaultValue = defaultValue;
        }

        public String getName() { return name; }
        public String getType() { return type; }
        public Object getDefaultValue() { return defaultValue; }
    }

    public static class WhereDef {
        public enum Kind { WHERE, OR_WHERE, WHERE_NULL, OR_WHERE_NULL, WHERE_NOT_NULL, OR_WHERE_NOT_NULL, WHERE_LIKE, OR_WHERE_LIKE, WHERE_NOT_LIKE }
        private final Kind kind;
        private final String column;
        private final String operator;
        private final Object value;

        public WhereDef(Kind kind, String column, String operator, Object value) {
            this.kind = kind;
            this.column = column;
            this.operator = operator;
            this.value = value;
        }

        public Kind getKind() { return kind; }
        public String getColumn() { return column; }
        public String getOperator() { return operator; }
        public Object getValue() { return value; }
    }

    public static class JoinDef {
        private final JoinTypes type;
        private final String table;
        private final String leftCol;
        private final String operator;
        private final String rightCol;

        public JoinDef(JoinTypes type, String table, String leftCol, String operator, String rightCol) {
            this.type = type;
            this.table = table;
            this.leftCol = leftCol;
            this.operator = operator;
            this.rightCol = rightCol;
        }

        public JoinTypes getType() { return type; }
        public String getTable() { return table; }
        public String getLeftCol() { return leftCol; }
        public String getOperator() { return operator; }
        public String getRightCol() { return rightCol; }
    }

    private String name;
    private String connectionName = "default";
    private Action action = Action.SELECT;
    private String modelName;
    private String tableName;
    private _AloftModel model;
    private Db db;

    private final List<ParamDef> params = new ArrayList<>();
    private final List<String> selectColumns = new ArrayList<>();
    private final List<WhereDef> whereClauses = new ArrayList<>();
    private final LinkedHashMap<String, Object> values = new LinkedHashMap<>();
    private final List<JoinDef> joins = new ArrayList<>();

    private String orderByColumn;
    private OrderBy orderByDirection = OrderBy.ASC;
    private String groupByColumn;
    private String havingColumn;
    private String havingOperator;
    private Object havingValue;
    private boolean distinct = false;
    private boolean single = false;
    private boolean withTrashed = false;
    private Object limitValue = null;   // Integer or ParamRef
    private Object offsetValue = null;  // Integer or ParamRef

    public _AloftQuery() { }

    public _AloftQuery(String name) {
        this.name = name;
    }

    public static ParamRef param(String name) {
        return new ParamRef(name);
    }

    // ------------------------------------------------------------------------
    // Fluent configuration
    // ------------------------------------------------------------------------

    public _AloftQuery named(String name) { this.name = name; return this; }
    public _AloftQuery connection(String connectionName) {
        if (connectionName != null && !connectionName.isBlank()) this.connectionName = connectionName.trim();
        return this;
    }
    public _AloftQuery on(Db db) { this.db = db; return this; }
    public _AloftQuery action(Action action) { if (action != null) this.action = action; return this; }
    public _AloftQuery from(String tableOrModel) { this.tableName = tableOrModel; return this; }
    public _AloftQuery modelName(String modelName) { this.modelName = modelName; return this; }
    public _AloftQuery forModel(_AloftModel model) {
        this.model = model;
        if (model != null) {
            this.modelName = model.getName();
            if (this.tableName == null || this.tableName.isBlank()) {
                this.tableName = model.getTableName();
            }
            if (this.db == null && model.getDb() != null) {
                this.db = model.getDb();
            }
        }
        return this;
    }

    public _AloftQuery addParam(String name, String type, Object defaultValue) {
        if (name != null && !name.isBlank()) {
            this.params.add(new ParamDef(name, type, defaultValue));
        }
        return this;
    }

    public _AloftQuery select(String... columns) {
        if (columns != null) {
            for (String c : columns) {
                if (c != null && !c.isBlank()) this.selectColumns.add(c.trim());
            }
        }
        return this;
    }

    public _AloftQuery where(String col, Object val) { return where(col, "=", val); }
    public _AloftQuery where(String col, String op, Object val) {
        this.whereClauses.add(new WhereDef(WhereDef.Kind.WHERE, col, normalizeOp(op), val));
        return this;
    }

    public _AloftQuery orWhere(String col, Object val) { return orWhere(col, "=", val); }
    public _AloftQuery orWhere(String col, String op, Object val) {
        this.whereClauses.add(new WhereDef(WhereDef.Kind.OR_WHERE, col, normalizeOp(op), val));
        return this;
    }

    public _AloftQuery whereNull(String col) {
        this.whereClauses.add(new WhereDef(WhereDef.Kind.WHERE_NULL, col, null, null));
        return this;
    }

    public _AloftQuery whereNotNull(String col) {
        this.whereClauses.add(new WhereDef(WhereDef.Kind.WHERE_NOT_NULL, col, null, null));
        return this;
    }

    public _AloftQuery whereLike(String col, Object pattern) {
        this.whereClauses.add(new WhereDef(WhereDef.Kind.WHERE_LIKE, col, "LIKE", pattern));
        return this;
    }

    public _AloftQuery addWhere(WhereDef def) {
        if (def != null) this.whereClauses.add(def);
        return this;
    }

    public _AloftQuery set(String col, Object val) {
        if (col != null && !col.isBlank()) this.values.put(col, val);
        return this;
    }

    public _AloftQuery setAll(Map<String, Object> vals) {
        if (vals != null) this.values.putAll(vals);
        return this;
    }

    public _AloftQuery join(JoinTypes type, String table, String leftCol, String op, String rightCol) {
        this.joins.add(new JoinDef(type != null ? type : JoinTypes.INNER_JOIN, table, leftCol, normalizeOp(op), rightCol));
        return this;
    }

    public _AloftQuery orderBy(String col, String dir) {
        this.orderByColumn = col;
        this.orderByDirection = "desc".equalsIgnoreCase(dir) ? OrderBy.DESC : OrderBy.ASC;
        return this;
    }

    public _AloftQuery groupBy(String col) { this.groupByColumn = col; return this; }
    public _AloftQuery having(String col, String op, Object val) {
        this.havingColumn = col;
        this.havingOperator = normalizeOp(op);
        this.havingValue = val;
        return this;
    }

    public _AloftQuery distinct(boolean distinct) { this.distinct = distinct; return this; }
    public _AloftQuery single(boolean single) { this.single = single; return this; }
    public _AloftQuery withTrashed(boolean withTrashed) { this.withTrashed = withTrashed; return this; }
    public _AloftQuery limit(Object limit) { this.limitValue = limit; return this; }
    public _AloftQuery offset(Object offset) { this.offsetValue = offset; return this; }

    // ------------------------------------------------------------------------
    // Getters
    // ------------------------------------------------------------------------

    public String getName() { return name; }
    public String getConnectionName() { return connectionName; }
    public Action getAction() { return action; }
    public String getModelName() { return modelName; }
    public String getTableName() { return tableName != null ? tableName : (model != null ? model.getTableName() : null); }
    public _AloftModel getModel() { return model; }
    public List<ParamDef> getParams() { return Collections.unmodifiableList(params); }
    public List<String> getSelectColumns() { return Collections.unmodifiableList(selectColumns); }
    public List<WhereDef> getWhereClauses() { return Collections.unmodifiableList(whereClauses); }
    public Map<String, Object> getValues() { return Collections.unmodifiableMap(values); }
    public boolean isSingle() { return single; }

    // ------------------------------------------------------------------------
    // Execution (positional & named arguments)
    // ------------------------------------------------------------------------

    public Object call(Object... positionalArgs) {
        return call(this.db, bindPositional(positionalArgs));
    }

    public Object call(Db targetDb, Object... positionalArgs) {
        return call(targetDb, bindPositional(positionalArgs));
    }

    public Object call(Db targetDb, Map<String, Object> namedArgs) {
        Map<String, Object> bound = resolveBoundArgs(namedArgs);
        return switch (action) {
            case SELECT -> single ? first(targetDb, bound) : get(targetDb, bound);
            case COUNT -> count(targetDb, bound);
            case INSERT, UPDATE, DELETE -> {
                run(targetDb, bound);
                yield Boolean.TRUE;
            }
        };
    }

    public AloftModelCollection get(Object... positionalArgs) {
        return get(this.db, bindPositional(positionalArgs));
    }

    public AloftModelCollection get(Db targetDb, Object... positionalArgs) {
        return get(targetDb, bindPositional(positionalArgs));
    }

    public AloftModelCollection get(Db targetDb, Map<String, Object> namedArgs) {
        Db activeDb = requireDb(targetDb);
        Map<String, Object> bound = resolveBoundArgs(namedArgs);
        SqlQuery q = activeDb.query().table(requireTable());

        if (selectColumns.isEmpty()) {
            if (model != null) {
                q.select(model.getAllColumnNames());
            } else {
                q.select();
            }
        } else {
            String[] cols = new String[selectColumns.size()];
            for (int i = 0; i < selectColumns.size(); i++) {
                cols[i] = resolveCol(selectColumns.get(i));
            }
            q.select(cols);
        }

        applyWhereAndJoins(q, bound);
        applyModifiers(q, bound);

        QueryResults results = q.get();
        AloftModelCollection collection = new AloftModelCollection();
        if (results != null && results.getList() != null) {
            for (Record record : results.getList()) {
                collection.add(AloftModelObject.fromRecord(model, activeDb, record));
            }
        }
        return collection;
    }

    public AloftModelObject first(Object... positionalArgs) {
        return first(this.db, bindPositional(positionalArgs));
    }

    public AloftModelObject first(Db targetDb, Object... positionalArgs) {
        return first(targetDb, bindPositional(positionalArgs));
    }

    public AloftModelObject first(Db targetDb, Map<String, Object> namedArgs) {
        Object prevLimit = this.limitValue;
        this.limitValue = 1;
        try {
            return get(targetDb, namedArgs).first();
        } finally {
            this.limitValue = prevLimit;
        }
    }

    public long count(Object... positionalArgs) {
        return count(this.db, bindPositional(positionalArgs));
    }

    public long count(Db targetDb, Object... positionalArgs) {
        return count(targetDb, bindPositional(positionalArgs));
    }

    public long count(Db targetDb, Map<String, Object> namedArgs) {
        return get(targetDb, namedArgs).size();
    }

    public void run(Object... positionalArgs) {
        run(this.db, bindPositional(positionalArgs));
    }

    public void run(Db targetDb, Object... positionalArgs) {
        run(targetDb, bindPositional(positionalArgs));
    }

    public void run(Db targetDb, Map<String, Object> namedArgs) {
        Db activeDb = requireDb(targetDb);
        Map<String, Object> bound = resolveBoundArgs(namedArgs);
        String table = requireTable();

        switch (action) {
            case INSERT -> {
                LinkedHashMap<String, Object> row = new LinkedHashMap<>();
                for (Map.Entry<String, Object> e : values.entrySet()) {
                    row.put(resolveCol(e.getKey()), normalizeVal(resolveValue(e.getValue(), bound)));
                }
                if (model != null && model.usesTimestamps()) {
                    String now = Instant.now().toString();
                    row.putIfAbsent("created_at", now);
                    row.putIfAbsent("updated_at", now);
                }
                activeDb.query().table(table).insert(row).run();
            }
            case UPDATE -> {
                LinkedHashMap<String, Object> row = new LinkedHashMap<>();
                for (Map.Entry<String, Object> e : values.entrySet()) {
                    row.put(resolveCol(e.getKey()), normalizeVal(resolveValue(e.getValue(), bound)));
                }
                if (model != null && model.usesTimestamps()) {
                    row.putIfAbsent("updated_at", Instant.now().toString());
                }
                SqlQuery q = activeDb.query().table(table).update(row);
                applyWhereAndJoins(q, bound);
                q.run();
                if (model != null) {
                    for (Map.Entry<String, Object> changed : row.entrySet()) {
                        if (model.isStaticField(changed.getKey())) {
                            model.notifyStaticFieldChanged(changed.getKey(), null, null, changed.getValue());
                        }
                    }
                }
            }
            case DELETE -> {
                if (model != null && model.usesSoftDeletes() && !withTrashed) {
                    LinkedHashMap<String, Object> patch = new LinkedHashMap<>();
                    String now = Instant.now().toString();
                    patch.put("deleted_at", now);
                    if (model.usesTimestamps()) patch.put("updated_at", now);
                    SqlQuery q = activeDb.query().table(table).update(patch);
                    applyWhereAndJoins(q, bound);
                    q.run();
                } else {
                    SqlQuery q = activeDb.query().table(table);
                    applyWhereAndJoins(q, bound);
                    q.delete();
                }
            }
            default -> get(activeDb, bound);
        }
    }

    // ------------------------------------------------------------------------
    // Internal helpers
    // ------------------------------------------------------------------------

    private Map<String, Object> bindPositional(Object... positionalArgs) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        if (positionalArgs == null) return map;
        if (positionalArgs.length == 1 && positionalArgs[0] instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                map.put(String.valueOf(e.getKey()), e.getValue());
            }
            return map;
        }
        for (int i = 0; i < params.size() && i < positionalArgs.length; i++) {
            map.put(params.get(i).getName(), positionalArgs[i]);
        }
        return map;
    }

    private Map<String, Object> resolveBoundArgs(Map<String, Object> provided) {
        LinkedHashMap<String, Object> resolved = new LinkedHashMap<>();
        for (ParamDef p : params) {
            if (provided != null && provided.containsKey(p.getName())) {
                resolved.put(p.getName(), provided.get(p.getName()));
            } else if (p.getDefaultValue() != null) {
                resolved.put(p.getName(), p.getDefaultValue());
            }
        }
        if (provided != null) {
            for (Map.Entry<String, Object> e : provided.entrySet()) {
                resolved.putIfAbsent(e.getKey(), e.getValue());
            }
        }
        return resolved;
    }

    private Object resolveValue(Object raw, Map<String, Object> bound) {
        if (raw instanceof ParamRef ref) {
            if (!bound.containsKey(ref.getName())) {
                throw new IllegalArgumentException("Missing required query parameter '" + ref.getName()
                        + "'" + (name != null ? " in query '" + name + "'" : "") + ".");
            }
            return bound.get(ref.getName());
        }
        return raw;
    }

    private void applyWhereAndJoins(SqlQuery q, Map<String, Object> bound) {
        if (model != null && model.usesSoftDeletes() && !withTrashed) {
            q.whereNull("deleted_at");
        }
        for (WhereDef w : whereClauses) {
            String col = resolveCol(w.getColumn());
            switch (w.getKind()) {
                case WHERE -> q.where(col, w.getOperator(), normalizeVal(resolveValue(w.getValue(), bound)));
                case OR_WHERE -> q.orWhere(col, w.getOperator(), normalizeVal(resolveValue(w.getValue(), bound)));
                case WHERE_NULL -> q.whereNull(col);
                case OR_WHERE_NULL -> q.orWhereNull(col);
                case WHERE_NOT_NULL -> q.whereSet(col);
                case OR_WHERE_NOT_NULL -> q.orWhereSet(col);
                case WHERE_LIKE -> q.whereLike(col, String.valueOf(resolveValue(w.getValue(), bound)));
                case OR_WHERE_LIKE -> q.orWhereLike(col, String.valueOf(resolveValue(w.getValue(), bound)));
                case WHERE_NOT_LIKE -> q.whereNotLike(col, String.valueOf(resolveValue(w.getValue(), bound)));
            }
        }
        for (JoinDef jd : joins) {
            Join j = q.join(jd.getType(), jd.getTable());
            j.on(jd.getLeftCol(), jd.getOperator(), jd.getRightCol()).end();
        }
    }

    private void applyModifiers(SqlQuery q, Map<String, Object> bound) {
        if (distinct) q.distinct();
        if (groupByColumn != null && !groupByColumn.isBlank()) q.groupBy(resolveCol(groupByColumn));
        if (havingColumn != null && !havingColumn.isBlank()) {
            q.having(resolveCol(havingColumn), havingOperator, normalizeVal(resolveValue(havingValue, bound)));
        }
        if (orderByColumn != null && !orderByColumn.isBlank()) {
            q.orderBy(resolveCol(orderByColumn), orderByDirection);
        }
        if (limitValue != null) {
            Object lv = resolveValue(limitValue, bound);
            if (lv instanceof Number n) q.limit(n.intValue());
            else if (lv != null) q.limit(Integer.parseInt(String.valueOf(lv)));
        }
        if (offsetValue != null) {
            Object ov = resolveValue(offsetValue, bound);
            if (ov instanceof Number n) q.offset(n.intValue());
            else if (ov != null) q.offset(Integer.parseInt(String.valueOf(ov)));
        }
    }

    private String resolveCol(String col) {
        return model != null ? model.resolveColumnName(col) : col;
    }

    private static String normalizeOp(String op) {
        if (op == null || op.isBlank()) return "=";
        return switch (op.trim()) {
            case "==", "===" -> "=";
            case "!==", "<>" -> "!=";
            default -> op.trim();
        };
    }

    private static Object normalizeVal(Object val) {
        if (val instanceof Boolean b) return b ? 1 : 0;
        return val;
    }

    private Db requireDb(Db override) {
        Db active = override != null ? override : (this.db != null ? this.db : (model != null ? model.getDb() : null));
        if (active == null) {
            throw new IllegalStateException("No JFlux Db connection bound for query" + (name != null ? " '" + name + "'" : "") + ".");
        }
        return active;
    }

    private String requireTable() {
        String tbl = getTableName();
        if (tbl == null || tbl.isBlank()) {
            throw new IllegalStateException("No target table or model configured for query" + (name != null ? " '" + name + "'" : "") + ".");
        }
        return tbl;
    }

    public static Action parseAction(String raw) {
        if (raw == null || raw.isBlank()) return Action.SELECT;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "select", "get", "find", "read" -> Action.SELECT;
            case "insert", "create" -> Action.INSERT;
            case "update", "patch" -> Action.UPDATE;
            case "delete", "remove", "destroy" -> Action.DELETE;
            case "count" -> Action.COUNT;
            default -> throw new IllegalArgumentException("Unsupported query action '" + raw + "'.");
        };
    }
}
