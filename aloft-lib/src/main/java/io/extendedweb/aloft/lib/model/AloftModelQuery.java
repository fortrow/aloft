package io.extendedweb.aloft.lib.model;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.QueryResults;
import com.fortrow.jflux.db.supporting.SqlQuery;
import com.fortrow.jflux.db.supporting.sql.Join;
import com.fortrow.jflux.db.supporting.sql.JoinTypes;
import com.fortrow.jflux.db.supporting.sql.OrderBy;
import com.fortrow.jflux.db.supporting.sql.Record;
import io.extendedweb.aloft.lib._AloftModel;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Laravel Eloquent-inspired fluent query builder backed by JFlux 1.2.1 {@link SqlQuery}.
 */
public class AloftModelQuery {

    public static class Clause {
        public enum Kind { WHERE, OR_WHERE, WHERE_NULL, OR_WHERE_NULL, WHERE_NOT_NULL, OR_WHERE_NOT_NULL, WHERE_LIKE, OR_WHERE_LIKE, WHERE_NOT_LIKE }
        public final Kind kind;
        public final String column;
        public final String operator;
        public final Object value;

        public Clause(Kind kind, String column, String operator, Object value) {
            this.kind = kind;
            this.column = column;
            this.operator = operator;
            this.value = value;
        }
    }

    public static class JoinSpec {
        public final JoinTypes type;
        public final String table;
        public final String leftCol;
        public final String operator;
        public final String rightCol;

        public JoinSpec(JoinTypes type, String table, String leftCol, String operator, String rightCol) {
            this.type = type;
            this.table = table;
            this.leftCol = leftCol;
            this.operator = operator;
            this.rightCol = rightCol;
        }
    }

    private String modelName;
    private final _AloftModel parent;
    private Db db;

    private final List<String> selectedColumns = new ArrayList<>();
    private final List<Clause> clauses = new ArrayList<>();
    private final List<JoinSpec> joins = new ArrayList<>();
    private String orderByCol;
    private OrderBy orderByDir = OrderBy.ASC;
    private String groupByCol;
    private String havingCol;
    private String havingOp;
    private Object havingVal;
    private boolean distinct = false;
    private boolean includeTrashed = false;
    private boolean onlyTrashed = false;
    private int limit = -1;
    private int offset = -1;

    public AloftModelQuery(_AloftModel model) {
        this(model, model != null ? model.getDb() : null);
    }

    public AloftModelQuery(_AloftModel model, Db db) {
        this.parent = model;
        this.modelName = model != null ? model.getName() : null;
        this.db = db != null ? db : (model != null ? model.getDb() : null);
    }

    public AloftModelQuery on(Db db) {
        this.db = db;
        return this;
    }

    public String getModel() { return modelName; }

    public AloftModelQuery select(String... columns) {
        if (columns != null) {
            for (String col : columns) {
                if (col != null && !col.isBlank()) {
                    this.selectedColumns.add(resolveCol(col));
                }
            }
        }
        return this;
    }

    public AloftModelQuery where(String col, Object val) {
        return where(col, "=", val);
    }

    public AloftModelQuery where(String col, String op, Object val) {
        clauses.add(new Clause(Clause.Kind.WHERE, resolveCol(col), normalizeOp(op), normalizeVal(val)));
        return this;
    }

    public AloftModelQuery orWhere(String col, Object val) {
        return orWhere(col, "=", val);
    }

    public AloftModelQuery orWhere(String col, String op, Object val) {
        clauses.add(new Clause(Clause.Kind.OR_WHERE, resolveCol(col), normalizeOp(op), normalizeVal(val)));
        return this;
    }

    public AloftModelQuery whereNull(String col) {
        clauses.add(new Clause(Clause.Kind.WHERE_NULL, resolveCol(col), null, null));
        return this;
    }

    public AloftModelQuery orWhereNull(String col) {
        clauses.add(new Clause(Clause.Kind.OR_WHERE_NULL, resolveCol(col), null, null));
        return this;
    }

    public AloftModelQuery whereNotNull(String col) {
        clauses.add(new Clause(Clause.Kind.WHERE_NOT_NULL, resolveCol(col), null, null));
        return this;
    }

    public AloftModelQuery orWhereNotNull(String col) {
        clauses.add(new Clause(Clause.Kind.OR_WHERE_NOT_NULL, resolveCol(col), null, null));
        return this;
    }

    public AloftModelQuery whereLike(String col, String pattern) {
        clauses.add(new Clause(Clause.Kind.WHERE_LIKE, resolveCol(col), "LIKE", pattern));
        return this;
    }

    public AloftModelQuery orWhereLike(String col, String pattern) {
        clauses.add(new Clause(Clause.Kind.OR_WHERE_LIKE, resolveCol(col), "LIKE", pattern));
        return this;
    }

    public AloftModelQuery whereNotLike(String col, String pattern) {
        clauses.add(new Clause(Clause.Kind.WHERE_NOT_LIKE, resolveCol(col), "NOT LIKE", pattern));
        return this;
    }

    public AloftModelQuery withTrashed() {
        this.includeTrashed = true;
        this.onlyTrashed = false;
        return this;
    }

    public AloftModelQuery onlyTrashed() {
        this.includeTrashed = true;
        this.onlyTrashed = true;
        return this;
    }

    public AloftModelQuery orderBy(String col) {
        return orderBy(col, "asc");
    }

    public AloftModelQuery orderBy(String col, String direction) {
        this.orderByCol = resolveCol(col);
        this.orderByDir = ("desc".equalsIgnoreCase(direction)) ? OrderBy.DESC : OrderBy.ASC;
        return this;
    }

    public AloftModelQuery orderByDesc(String col) {
        return orderBy(col, "desc");
    }

    public AloftModelQuery latest() {
        return orderByDesc(parent != null && parent.usesTimestamps() ? "created_at" : (parent != null ? parent.getPrimaryKey() : "id"));
    }

    public AloftModelQuery oldest() {
        return orderBy(parent != null && parent.usesTimestamps() ? "created_at" : (parent != null ? parent.getPrimaryKey() : "id"), "asc");
    }

    public AloftModelQuery groupBy(String col) {
        this.groupByCol = resolveCol(col);
        return this;
    }

    public AloftModelQuery having(String col, String op, Object val) {
        this.havingCol = resolveCol(col);
        this.havingOp = normalizeOp(op);
        this.havingVal = normalizeVal(val);
        return this;
    }

    public AloftModelQuery distinct() {
        this.distinct = true;
        return this;
    }

    public AloftModelQuery join(JoinTypes type, String table, String leftCol, String op, String rightCol) {
        this.joins.add(new JoinSpec(type, table, leftCol, op, rightCol));
        return this;
    }

    public AloftModelQuery limit(int num) {
        this.limit = num;
        return this;
    }

    public AloftModelQuery take(int num) {
        return limit(num);
    }

    public AloftModelQuery offset(int num) {
        this.offset = num;
        return this;
    }

    public AloftModelQuery skip(int num) {
        return offset(num);
    }

    // ------------------------------------------------------------------------
    // Execution terminals
    // ------------------------------------------------------------------------

    public AloftModelCollection get() {
        Db targetDb = requireDb();
        SqlQuery q = targetDb.query().table(requireTable());
        if (selectedColumns.isEmpty()) {
            if (parent != null) {
                q.select(parent.getAllColumnNames());
            } else {
                q.select();
            }
        } else {
            q.select(selectedColumns.toArray(new String[0]));
        }
        applyClauses(q);
        applyModifiers(q);

        QueryResults results = q.get();
        AloftModelCollection collection = new AloftModelCollection();
        if (results != null && results.getList() != null) {
            for (Record r : results.getList()) {
                collection.add(AloftModelObject.fromRecord(parent, targetDb, r));
            }
        }
        return collection;
    }

    public AloftModelObject first() {
        int prevLimit = this.limit;
        this.limit = 1;
        try {
            return get().first();
        } finally {
            this.limit = prevLimit;
        }
    }

    public AloftModelObject firstOrFail() {
        AloftModelObject obj = first();
        if (obj == null) {
            throw new IllegalStateException("No matching record found for model '" + modelName + "'.");
        }
        return obj;
    }

    public AloftModelObject find(Object id) {
        String pk = parent != null ? parent.getPrimaryKey() : "id";
        return where(pk, "=", id).first();
    }

    public AloftModelObject findOrFail(Object id) {
        AloftModelObject obj = find(id);
        if (obj == null) {
            throw new IllegalStateException("Record with " + (parent != null ? parent.getPrimaryKey() : "id") + "=" + id + " not found on model '" + modelName + "'.");
        }
        return obj;
    }

    public long count() {
        return get().size();
    }

    public boolean exists() {
        return first() != null;
    }

    public List<Object> pluck(String column) {
        return get().pluck(column);
    }

    public AloftModelObject create(Map<String, Object> attrs) {
        AloftModelObject instance = new AloftModelObject(parent, requireDb());
        instance.fill(attrs);
        return instance.save(requireDb());
    }

    public void insert(Map<String, Object> row) {
        Db targetDb = requireDb();
        LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
        if (row != null) {
            for (Map.Entry<String, Object> e : row.entrySet()) {
                payload.put(resolveCol(e.getKey()), normalizeVal(e.getValue()));
            }
        }
        if (parent != null && parent.usesTimestamps()) {
            String now = Instant.now().toString();
            payload.putIfAbsent("created_at", now);
            payload.putIfAbsent("updated_at", now);
        }
        targetDb.query().table(requireTable()).insert(payload).run();
    }

    public void update(Map<String, Object> values) {
        if (values == null || values.isEmpty()) return;
        Db targetDb = requireDb();
        LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            payload.put(resolveCol(e.getKey()), normalizeVal(e.getValue()));
        }
        if (parent != null && parent.usesTimestamps()) {
            payload.putIfAbsent("updated_at", Instant.now().toString());
        }
        SqlQuery q = targetDb.query().table(requireTable()).update(payload);
        applyClauses(q);
        q.run();
    }

    public void delete() {
        if (parent != null && parent.usesSoftDeletes()) {
            LinkedHashMap<String, Object> patch = new LinkedHashMap<>();
            String now = Instant.now().toString();
            patch.put("deleted_at", now);
            if (parent.usesTimestamps()) patch.put("updated_at", now);
            Db targetDb = requireDb();
            SqlQuery q = targetDb.query().table(requireTable()).update(patch);
            applyClauses(q);
            q.run();
        } else {
            forceDelete();
        }
    }

    public void forceDelete() {
        Db targetDb = requireDb();
        SqlQuery q = targetDb.query().table(requireTable());
        applyClauses(q);
        q.delete();
    }

    public void restore() {
        if (parent == null || !parent.usesSoftDeletes()) return;
        Db targetDb = requireDb();
        LinkedHashMap<String, Object> patch = new LinkedHashMap<>();
        patch.put("deleted_at", null);
        if (parent.usesTimestamps()) patch.put("updated_at", Instant.now().toString());
        SqlQuery q = targetDb.query().table(requireTable()).update(patch);
        boolean prevOnly = this.onlyTrashed;
        boolean prevInc = this.includeTrashed;
        this.includeTrashed = true;
        this.onlyTrashed = false;
        try {
            applyClauses(q);
            q.run();
        } finally {
            this.includeTrashed = prevInc;
            this.onlyTrashed = prevOnly;
        }
    }

    public Map<String, Object> paginate(int page, int perPage) {
        int safePage = Math.max(1, page);
        int safePerPage = Math.max(1, perPage);
        int prevLimit = this.limit;
        int prevOffset = this.offset;
        this.limit = -1;
        this.offset = -1;
        long total = count();
        this.limit = safePerPage;
        this.offset = (safePage - 1) * safePerPage;
        AloftModelCollection slice;
        try {
            slice = get();
        } finally {
            this.limit = prevLimit;
            this.offset = prevOffset;
        }
        long lastPage = Math.max(1, (long) Math.ceil((double) total / safePerPage));
        LinkedHashMap<String, Object> meta = new LinkedHashMap<>();
        meta.put("data", slice.toMaps());
        meta.put("total", total);
        meta.put("per_page", safePerPage);
        meta.put("current_page", safePage);
        meta.put("last_page", lastPage);
        return meta;
    }

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    private void applyClauses(SqlQuery q) {
        if (parent != null && parent.usesSoftDeletes()) {
            if (onlyTrashed) {
                q.whereSet("deleted_at");
            } else if (!includeTrashed) {
                q.whereNull("deleted_at");
            }
        }
        for (Clause c : clauses) {
            switch (c.kind) {
                case WHERE -> q.where(c.column, c.operator, c.value);
                case OR_WHERE -> q.orWhere(c.column, c.operator, c.value);
                case WHERE_NULL -> q.whereNull(c.column);
                case OR_WHERE_NULL -> q.orWhereNull(c.column);
                case WHERE_NOT_NULL -> q.whereSet(c.column);
                case OR_WHERE_NOT_NULL -> q.orWhereSet(c.column);
                case WHERE_LIKE -> q.whereLike(c.column, String.valueOf(c.value));
                case OR_WHERE_LIKE -> q.orWhereLike(c.column, String.valueOf(c.value));
                case WHERE_NOT_LIKE -> q.whereNotLike(c.column, String.valueOf(c.value));
            }
        }
        for (JoinSpec js : joins) {
            Join j = q.join(js.type, js.table);
            j.on(js.leftCol, js.operator, js.rightCol).end();
        }
    }

    private void applyModifiers(SqlQuery q) {
        if (distinct) q.distinct();
        if (groupByCol != null && !groupByCol.isBlank()) q.groupBy(groupByCol);
        if (havingCol != null && !havingCol.isBlank()) q.having(havingCol, havingOp, havingVal);
        if (orderByCol != null && !orderByCol.isBlank()) q.orderBy(orderByCol, orderByDir);
        if (limit >= 0) q.limit(limit);
        if (offset >= 0) q.offset(offset);
    }

    private String resolveCol(String col) {
        return parent != null ? parent.resolveColumnName(col) : col;
    }

    private String normalizeOp(String op) {
        if (op == null || op.isBlank()) return "=";
        return switch (op.trim()) {
            case "==", "===" -> "=";
            case "!==", "<>" -> "!=";
            default -> op.trim();
        };
    }

    private Object normalizeVal(Object val) {
        if (val instanceof Boolean b) return b ? 1 : 0;
        return val;
    }

    private Db requireDb() {
        Db target = this.db != null ? this.db : (parent != null ? parent.getDb() : null);
        if (target == null) {
            throw new IllegalStateException("No JFlux Db connection bound to model '" + modelName + "'.");
        }
        return target;
    }

    private String requireTable() {
        if (parent == null || parent.getTableName() == null || parent.getTableName().isBlank()) {
            throw new IllegalStateException("No table name configured for model '" + modelName + "'.");
        }
        return parent.getTableName();
    }
}
