package io.extendedweb.aloft.lib.lang.structure;

import com.fortrow.jflux.db.Db;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftQuery;
import io.extendedweb.aloft.lib.model.AloftModelCollection;
import io.extendedweb.aloft.lib.model.AloftModelObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * High-level Aloft query set / dispatcher & inline query factory.
 *
 * Supports both patterns:
 * 1. Instantiating a query inline as a function/builder:
 *    {@code AloftQuery.of(userModel).where("role", "admin").get(db)}
 * 2. Defining queries inside a query set class and calling them by function name:
 *    {@code querySet.call("findActiveUsers", db, "admin")}
 */
public class AloftQuery {

    private final String setName;
    private Db defaultDb;
    private final LinkedHashMap<String, _AloftQuery> queries = new LinkedHashMap<>();

    public AloftQuery() {
        this("default", null);
    }

    public AloftQuery(String setName) {
        this(setName, null);
    }

    public AloftQuery(String setName, Db defaultDb) {
        this.setName = setName;
        this.defaultDb = defaultDb;
    }

    // ------------------------------------------------------------------------
    // Inline / functional query factories
    // ------------------------------------------------------------------------

    public static _AloftQuery of(_AloftModel model) {
        return new _AloftQuery().forModel(model);
    }

    public static _AloftQuery from(String table) {
        return new _AloftQuery().from(table);
    }

    public static _AloftQuery named(String name) {
        return new _AloftQuery(name);
    }

    // ------------------------------------------------------------------------
    // Query set registration & dispatch by function name
    // ------------------------------------------------------------------------

    public String getSetName() {
        return setName;
    }

    public AloftQuery on(Db db) {
        this.defaultDb = db;
        return this;
    }

    public AloftQuery register(_AloftQuery query) {
        if (query == null || query.getName() == null || query.getName().isBlank()) {
            throw new IllegalArgumentException("Named query required when registering into an AloftQuery set.");
        }
        queries.put(query.getName(), query);
        return this;
    }

    public AloftQuery register(String functionName, _AloftQuery query) {
        if (functionName == null || functionName.isBlank() || query == null) return this;
        queries.put(functionName, query);
        return this;
    }

    public boolean has(String functionName) {
        return functionName != null && queries.containsKey(functionName);
    }

    public _AloftQuery getQuery(String functionName) {
        return functionName == null ? null : queries.get(functionName);
    }

    public Set<String> getQueryNames() {
        return Collections.unmodifiableSet(queries.keySet());
    }

    public Object call(String functionName, Object... positionalArgs) {
        return require(functionName).call(defaultDb, positionalArgs);
    }

    public Object call(String functionName, Db db, Object... positionalArgs) {
        return require(functionName).call(db != null ? db : defaultDb, positionalArgs);
    }

    public Object call(String functionName, Db db, Map<String, Object> namedArgs) {
        return require(functionName).call(db != null ? db : defaultDb, namedArgs);
    }

    public AloftModelCollection get(String functionName, Object... positionalArgs) {
        return require(functionName).get(defaultDb, positionalArgs);
    }

    public AloftModelCollection get(String functionName, Db db, Object... positionalArgs) {
        return require(functionName).get(db != null ? db : defaultDb, positionalArgs);
    }

    public AloftModelObject first(String functionName, Object... positionalArgs) {
        return require(functionName).first(defaultDb, positionalArgs);
    }

    public AloftModelObject first(String functionName, Db db, Object... positionalArgs) {
        return require(functionName).first(db != null ? db : defaultDb, positionalArgs);
    }

    public long count(String functionName, Object... positionalArgs) {
        return require(functionName).count(defaultDb, positionalArgs);
    }

    public void run(String functionName, Object... positionalArgs) {
        require(functionName).run(defaultDb, positionalArgs);
    }

    public void run(String functionName, Db db, Object... positionalArgs) {
        require(functionName).run(db != null ? db : defaultDb, positionalArgs);
    }

    private _AloftQuery require(String functionName) {
        _AloftQuery q = queries.get(functionName);
        if (q == null) {
            throw new IllegalArgumentException("Query '" + functionName + "' is not defined in query set '" + setName + "'.");
        }
        return q;
    }
}
