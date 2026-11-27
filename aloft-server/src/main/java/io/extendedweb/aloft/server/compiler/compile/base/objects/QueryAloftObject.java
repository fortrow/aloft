package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.supporting.sql.JoinTypes;
import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftQuery;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObjectProperty;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compiles Aloft {@code query} declarations in both supported forms:
 * <ol>
 *   <li>Top-level or class-scoped named query classes callable by function name:
 *       {@code query findActiveUsers(role) { from: User; where: { role: role, active: true }; limit: 25 }}</li>
 *   <li>Inline functional query instantiations inside components, models, classes, callables, or functions:
 *       {@code admins = query(role) { from: User; where: { role: role } }} or {@code all = query { from: User }}</li>
 * </ol>
 */
public class QueryAloftObject extends AloftObject {

    private static final Set<String> ALLOWED_PROPERTIES = Set.of(
            "from", "model", "table", "connection", "action",
            "select", "where", "values", "set", "join",
            "orderBy", "groupBy", "having",
            "limit", "offset", "distinct", "first", "single", "withTrashed"
    );

    // Declared without inline initializers (super() invokes compile())
    private Db connection;
    private String explicitConnectionName;
    private boolean inline;
    private String assignedVariableName;
    private String ownerScopeName;

    private _AloftQuery.Action action;
    private String fromTarget;
    private String explicitTable;
    private List<_AloftQuery.ParamDef> params;
    private Set<String> paramNames;
    private List<String> selectColumns;
    private List<_AloftQuery.WhereDef> whereClauses;
    private LinkedHashMap<String, Object> writeValues;
    private List<_AloftQuery.JoinDef> joins;
    private String orderByColumn;
    private String orderByDirection;
    private String groupByColumn;
    private String havingColumn;
    private String havingOperator;
    private Object havingValue;
    private boolean distinct;
    private boolean single;
    private boolean withTrashed;
    private Object limitValue;
    private Object offsetValue;

    public QueryAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    private QueryAloftObject(AloftParser.QueryContext ctx, CompiledObjectsRegister register, File file,
                             boolean inline, String assignedVarName, String ownerScopeName) throws CompilerException {
        super(ctx, register, file);
        this.inline = inline;
        this.assignedVariableName = assignedVarName;
        this.ownerScopeName = ownerScopeName;
        if ((this.fromTarget == null || this.fromTarget.isBlank()) && ownerScopeName != null && !ownerScopeName.isBlank()) {
            // Allow queries inside a model to default their target to the owning model if omitted
            if (register != null && register.hasModel(ownerScopeName)) {
                this.fromTarget = ownerScopeName;
            }
        }
    }

    public static QueryAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.QueryContext queryCtx = root.get(index).query();
        if (!__.isset(queryCtx)) return null;
        QueryAloftObject obj = new QueryAloftObject(queryCtx, register, file);
        if (obj.getQueryName() != null && !obj.getQueryName().isBlank()) {
            ContextContainer cc = new ContextContainer(queryCtx, file);
            register.register(QueryAloftObject.class, obj, cc);
            register.registerQuery(obj, cc);
        }
        return obj;
    }

    public static QueryAloftObject fromInlineContext(AloftParser.QueryContext ctx, CompiledObjectsRegister register, File file,
                                                     String assignedVarName, String ownerScopeName) throws CompilerException {
        return new QueryAloftObject(ctx, register, file, true, assignedVarName, ownerScopeName);
    }

    public static QueryAloftObject fromNestedContext(AloftParser.QueryContext ctx, CompiledObjectsRegister register, File file,
                                                     String ownerScopeName) throws CompilerException {
        return new QueryAloftObject(ctx, register, file, false, null, ownerScopeName);
    }

    @Override
    public List<AloftParser.SyntaxContext> preCompile(ParserRuleContext ctx) {
        if (ctx instanceof AloftParser.QueryContext qCtx) {
            if (__.isset(qCtx.model_name())) {
                named(qCtx.model_name().getText());
            } else {
                named("__inline_query_" + qCtx.getStart().getLine() + "_" + qCtx.getStart().getCharPositionInLine());
            }
            return qCtx.curly_block().syntax();
        }
        return super.preCompile(ctx);
    }

    public void linkConnection(Db db) { this.connection = db; }
    public Db getConnection() { return this.connection; }

    public String connectionName() {
        if (explicitConnectionName != null && !explicitConnectionName.isBlank()) return explicitConnectionName;
        if (getName() != null && getName().contains("@")) return getName().split("@")[1];
        return "default";
    }

    public String getQueryName() {
        String raw = getName();
        if (raw == null) return null;
        if (raw.startsWith("__inline_query_")) return assignedVariableName;
        if (raw.contains("@")) return raw.split("@")[0];
        return raw;
    }

    public boolean isInline() { return inline; }
    public String getAssignedVariableName() { return assignedVariableName; }
    public String getOwnerScopeName() { return ownerScopeName; }
    public _AloftQuery.Action getAction() { return action; }
    public String getFromTarget() { return fromTarget; }
    public String getExplicitTable() { return explicitTable; }
    public List<_AloftQuery.ParamDef> getParams() { return params == null ? Collections.emptyList() : Collections.unmodifiableList(params); }
    public List<String> getSelectColumns() { return selectColumns == null ? Collections.emptyList() : Collections.unmodifiableList(selectColumns); }
    public List<_AloftQuery.WhereDef> getWhereClauses() { return whereClauses == null ? Collections.emptyList() : Collections.unmodifiableList(whereClauses); }
    public Map<String, Object> getWriteValues() { return writeValues == null ? Collections.emptyMap() : Collections.unmodifiableMap(writeValues); }
    public List<_AloftQuery.JoinDef> getJoins() { return joins == null ? Collections.emptyList() : Collections.unmodifiableList(joins); }
    public String getOrderByColumn() { return orderByColumn; }
    public String getOrderByDirection() { return orderByDirection; }
    public String getGroupByColumn() { return groupByColumn; }
    public String getHavingColumn() { return havingColumn; }
    public String getHavingOperator() { return havingOperator; }
    public Object getHavingValue() { return havingValue; }
    public boolean isDistinct() { return distinct; }
    public boolean isSingle() { return single; }
    public boolean isWithTrashed() { return withTrashed; }
    public Object getLimitValue() { return limitValue; }
    public Object getOffsetValue() { return offsetValue; }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() { return false; }

    @Override
    public String namedVar() { return "model_name"; }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.action = _AloftQuery.Action.SELECT;
        this.params = new ArrayList<>();
        this.paramNames = new HashSet<>();
        this.selectColumns = new ArrayList<>();
        this.whereClauses = new ArrayList<>();
        this.writeValues = new LinkedHashMap<>();
        this.joins = new ArrayList<>();
        this.orderByDirection = "asc";
        this.distinct = false;
        this.single = false;
        this.withTrashed = false;

        if (ctx instanceof AloftParser.QueryContext qCtx && __.isset(qCtx.param_decl_list())) {
            parseParams(qCtx.param_decl_list());
        }

        Set<String> seenProps = new HashSet<>();
        for (AloftParser.SyntaxContext item : syntax) {
            if (__.isset(item.property())) {
                parseQueryProperty(item.property(), seenProps);
            }
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
    }

    private void parseParams(AloftParser.Param_decl_listContext listCtx) {
        if (!__.isset(listCtx.param_decl_items())) return;
        for (AloftParser.Param_declContext p : listCtx.param_decl_items().param_decl()) {
            String pName = __.isset(p.var_name()) ? p.var_name().getText() : p.html_element().getText();
            String pType = __.isset(p.var_type()) ? p.var_type().getText() : "dynamic";
            Object defaultVal = __.isset(p.expression()) ? ModelAloftObject.parseLiteralText(p.expression().getText()) : null;
            this.params.add(new _AloftQuery.ParamDef(pName, pType, defaultVal));
            this.paramNames.add(pName);
        }
    }

    private void parseQueryProperty(AloftParser.PropertyContext prop, Set<String> seenProps) throws CompilerException {
        String key = prop.property_name().getText();
        ContextContainer cc = new ContextContainer(prop, file);
        if (!ALLOWED_PROPERTIES.contains(key)) {
            cc.e("Unknown property '" + key + "' in query '" + getName() + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        if (!seenProps.add(key)) {
            cc.e("Duplicate property '" + key + "' in query '" + getName() + "'.", CompilerException.ExceptionType.CRITICAL);
        }

        AloftParser.Property_valueContext val = prop.property_value();
        switch (key) {
            case "from", "model" -> this.fromTarget = unquote(val.getText());
            case "table" -> this.explicitTable = unquote(val.getText());
            case "connection" -> this.explicitConnectionName = unquote(val.getText());
            case "action" -> {
                try {
                    this.action = _AloftQuery.parseAction(unquote(val.getText()));
                } catch (IllegalArgumentException e) {
                    cc.e(e.getMessage(), CompilerException.ExceptionType.CRITICAL);
                }
            }
            case "select" -> this.selectColumns.addAll(parseStringList(val));
            case "where" -> parseWhereProperty(val, cc);
            case "values", "set" -> parseWriteValues(val, cc);
            case "join" -> parseJoinProperty(val, cc);
            case "orderBy" -> parseOrderBy(val);
            case "groupBy" -> this.groupByColumn = unquote(val.getText());
            case "having" -> parseHaving(val, cc);
            case "limit" -> this.limitValue = resolveParamOrLiteral(val);
            case "offset" -> this.offsetValue = resolveParamOrLiteral(val);
            case "distinct" -> this.distinct = parseBool(val.getText(), key, cc);
            case "first", "single" -> this.single = parseBool(val.getText(), key, cc);
            case "withTrashed" -> this.withTrashed = parseBool(val.getText(), key, cc);
            default -> { }
        }
    }

    private void parseWhereProperty(AloftParser.Property_valueContext val, ContextContainer cc) throws CompilerException {
        if (__.isset(val.object_literal())) {
            for (AloftParser.Object_entryContext entry : val.object_literal().object_entry()) {
                String col = unquote(__.isset(entry.property_name()) ? entry.property_name().getText() : entry.string().getText());
                AloftParser.Property_valueContext entryVal = entry.property_value();
                if (__.isset(entryVal.object_literal())) {
                    // { age: { op: ">=", val: minAge } }
                    Map<String, AloftParser.Property_valueContext> sub = objectEntries(entryVal.object_literal());
                    addConditionFromMap(col, sub, cc);
                } else {
                    Object bound = resolveParamOrLiteral(entryVal);
                    this.whereClauses.add(new _AloftQuery.WhereDef(_AloftQuery.WhereDef.Kind.WHERE, col, "=", bound));
                }
            }
            return;
        }
        if (__.isset(val.array())) {
            for (AloftParser.Property_valueContext item : val.array().property_value()) {
                if (!__.isset(item.object_literal())) {
                    cc.e("Array entries in query 'where' must be condition objects { col, op, val }.", CompilerException.ExceptionType.CRITICAL);
                }
                Map<String, AloftParser.Property_valueContext> sub = objectEntries(item.object_literal());
                AloftParser.Property_valueContext colCtx = sub.containsKey("col") ? sub.get("col") : sub.get("column");
                if (colCtx == null) {
                    cc.e("Condition object in query 'where' requires 'col' or 'column'.", CompilerException.ExceptionType.CRITICAL);
                }
                addConditionFromMap(unquote(colCtx.getText()), sub, cc);
            }
            return;
        }
        cc.e("Query 'where' property must be an object literal or array of condition objects.", CompilerException.ExceptionType.CRITICAL);
    }

    private void addConditionFromMap(String col, Map<String, AloftParser.Property_valueContext> sub, ContextContainer cc) throws CompilerException {
        boolean isOr = sub.containsKey("or") && "true".equalsIgnoreCase(unquote(sub.get("or").getText()));
        if (sub.containsKey("isNull") && "true".equalsIgnoreCase(unquote(sub.get("isNull").getText()))) {
            this.whereClauses.add(new _AloftQuery.WhereDef(
                    isOr ? _AloftQuery.WhereDef.Kind.OR_WHERE_NULL : _AloftQuery.WhereDef.Kind.WHERE_NULL, col, null, null));
            return;
        }
        if (sub.containsKey("isNotNull") && "true".equalsIgnoreCase(unquote(sub.get("isNotNull").getText()))) {
            this.whereClauses.add(new _AloftQuery.WhereDef(
                    isOr ? _AloftQuery.WhereDef.Kind.OR_WHERE_NOT_NULL : _AloftQuery.WhereDef.Kind.WHERE_NOT_NULL, col, null, null));
            return;
        }
        String op = sub.containsKey("op") ? unquote(sub.get("op").getText())
                : (sub.containsKey("operator") ? unquote(sub.get("operator").getText()) : "=");
        AloftParser.Property_valueContext vCtx = sub.containsKey("val") ? sub.get("val") : sub.get("value");
        Object v = vCtx != null ? resolveParamOrLiteral(vCtx) : null;

        if ("like".equalsIgnoreCase(op)) {
            this.whereClauses.add(new _AloftQuery.WhereDef(
                    isOr ? _AloftQuery.WhereDef.Kind.OR_WHERE_LIKE : _AloftQuery.WhereDef.Kind.WHERE_LIKE, col, "LIKE", v));
        } else if ("not like".equalsIgnoreCase(op)) {
            this.whereClauses.add(new _AloftQuery.WhereDef(_AloftQuery.WhereDef.Kind.WHERE_NOT_LIKE, col, "NOT LIKE", v));
        } else {
            this.whereClauses.add(new _AloftQuery.WhereDef(
                    isOr ? _AloftQuery.WhereDef.Kind.OR_WHERE : _AloftQuery.WhereDef.Kind.WHERE, col, op, v));
        }
    }

    private void parseWriteValues(AloftParser.Property_valueContext val, ContextContainer cc) throws CompilerException {
        if (!__.isset(val.object_literal())) {
            cc.e("Query 'values'/'set' property must be an object literal.", CompilerException.ExceptionType.CRITICAL);
        }
        for (AloftParser.Object_entryContext entry : val.object_literal().object_entry()) {
            String col = unquote(__.isset(entry.property_name()) ? entry.property_name().getText() : entry.string().getText());
            this.writeValues.put(col, resolveParamOrLiteral(entry.property_value()));
        }
    }

    private void parseJoinProperty(AloftParser.Property_valueContext val, ContextContainer cc) throws CompilerException {
        if (__.isset(val.object_literal())) {
            addJoinFromMap(objectEntries(val.object_literal()), cc);
        } else if (__.isset(val.array())) {
            for (AloftParser.Property_valueContext item : val.array().property_value()) {
                if (__.isset(item.object_literal())) {
                    addJoinFromMap(objectEntries(item.object_literal()), cc);
                }
            }
        }
    }

    private void addJoinFromMap(Map<String, AloftParser.Property_valueContext> map, ContextContainer cc) throws CompilerException {
        if (!map.containsKey("table")) {
            cc.e("Join definition requires 'table'.", CompilerException.ExceptionType.CRITICAL);
        }
        String tbl = unquote(map.get("table").getText());
        String typeStr = map.containsKey("type") ? unquote(map.get("type").getText()).toLowerCase(Locale.ROOT) : "inner";
        JoinTypes jt = switch (typeStr) {
            case "left" -> JoinTypes.LEFT_JOIN;
            case "right" -> JoinTypes.RIGHT_JOIN;
            case "full" -> JoinTypes.FULL_JOIN;
            default -> JoinTypes.INNER_JOIN;
        };
        String left = map.containsKey("left") ? unquote(map.get("left").getText()) : "";
        String op = map.containsKey("op") ? unquote(map.get("op").getText()) : "=";
        String right = map.containsKey("right") ? unquote(map.get("right").getText()) : "";
        if (map.containsKey("on")) {
            String[] parts = unquote(map.get("on").getText()).trim().split("\\s+");
            if (parts.length == 3) {
                left = parts[0];
                op = parts[1];
                right = parts[2];
            }
        }
        this.joins.add(new _AloftQuery.JoinDef(jt, tbl, left, op, right));
    }

    private void parseOrderBy(AloftParser.Property_valueContext val) {
        if (__.isset(val.object_literal())) {
            Map<String, AloftParser.Property_valueContext> map = objectEntries(val.object_literal());
            if (map.containsKey("column")) this.orderByColumn = unquote(map.get("column").getText());
            else if (map.containsKey("col")) this.orderByColumn = unquote(map.get("col").getText());
            if (map.containsKey("direction")) this.orderByDirection = unquote(map.get("direction").getText());
            else if (map.containsKey("dir")) this.orderByDirection = unquote(map.get("dir").getText());
            return;
        }
        String raw = unquote(val.getText()).trim();
        String[] parts = raw.split("\\s+");
        this.orderByColumn = parts[0];
        this.orderByDirection = parts.length > 1 ? parts[1] : "asc";
    }

    private void parseHaving(AloftParser.Property_valueContext val, ContextContainer cc) throws CompilerException {
        if (!__.isset(val.object_literal())) {
            cc.e("Query 'having' must be an object literal { col, op, val }.", CompilerException.ExceptionType.CRITICAL);
        }
        Map<String, AloftParser.Property_valueContext> map = objectEntries(val.object_literal());
        AloftParser.Property_valueContext col = map.containsKey("col") ? map.get("col") : map.get("column");
        AloftParser.Property_valueContext v = map.containsKey("val") ? map.get("val") : map.get("value");
        this.havingColumn = col != null ? unquote(col.getText()) : null;
        this.havingOperator = map.containsKey("op") ? unquote(map.get("op").getText()) : "=";
        this.havingValue = v != null ? resolveParamOrLiteral(v) : null;
    }

    /**
     * Resolves a value in a query property:
     * - Quoted string: literal string (unless prefixed with ':' and matching a declared param? No, quoted is always literal; unquoted identifier matching paramName or prefixed with ':' is a {@link _AloftQuery.ParamRef}!)
     */
    private Object resolveParamOrLiteral(AloftParser.Property_valueContext val) {
        String raw = val.getText().trim();
        boolean isQuoted = (raw.startsWith("\"") && raw.endsWith("\"")) || (raw.startsWith("'") && raw.endsWith("'"));
        if (isQuoted) {
            return raw.substring(1, raw.length() - 1);
        }
        if (raw.startsWith(":") && raw.length() > 1) {
            return _AloftQuery.param(raw.substring(1));
        }
        if (this.paramNames != null && this.paramNames.contains(raw)) {
            return _AloftQuery.param(raw);
        }
        return ModelAloftObject.parseLiteralText(raw);
    }

    /**
     * Builds an executable {@link _AloftQuery} runtime object, automatically binding
     * the target {@link _AloftModel} if {@code from}/{@code model} matches a compiled model.
     */
    public _AloftQuery buildQuery(CompiledObjectsRegister register) {
        return buildQuery(register, this.connection);
    }

    public _AloftQuery buildQuery(CompiledObjectsRegister register, Db db) {
        _AloftQuery q = new _AloftQuery(getQueryName());
        q.connection(connectionName());
        q.action(this.action != null ? this.action : _AloftQuery.Action.SELECT);

        if (this.fromTarget != null && !this.fromTarget.isBlank()) {
            if (register != null && register.hasModel(this.fromTarget)) {
                _AloftModel model = register.getModel(this.fromTarget).buildModel(db);
                q.forModel(model);
            } else {
                q.from(this.fromTarget);
            }
        }
        if (this.explicitTable != null && !this.explicitTable.isBlank()) {
            q.from(this.explicitTable);
        }
        if (db != null) {
            q.on(db);
        }

        if (this.params != null) {
            for (_AloftQuery.ParamDef p : this.params) {
                q.addParam(p.getName(), p.getType(), p.getDefaultValue());
            }
        }
        if (this.selectColumns != null && !this.selectColumns.isEmpty()) {
            q.select(this.selectColumns.toArray(new String[0]));
        }
        if (this.whereClauses != null) {
            for (_AloftQuery.WhereDef w : this.whereClauses) {
                q.addWhere(w);
            }
        }
        if (this.writeValues != null && !this.writeValues.isEmpty()) {
            q.setAll(this.writeValues);
        }
        if (this.joins != null) {
            for (_AloftQuery.JoinDef j : this.joins) {
                q.join(j.getType(), j.getTable(), j.getLeftCol(), j.getOperator(), j.getRightCol());
            }
        }
        if (this.orderByColumn != null && !this.orderByColumn.isBlank()) {
            q.orderBy(this.orderByColumn, this.orderByDirection);
        }
        if (this.groupByColumn != null && !this.groupByColumn.isBlank()) {
            q.groupBy(this.groupByColumn);
        }
        if (this.havingColumn != null && !this.havingColumn.isBlank()) {
            q.having(this.havingColumn, this.havingOperator, this.havingValue);
        }
        q.distinct(this.distinct);
        q.single(this.single);
        q.withTrashed(this.withTrashed);
        if (this.limitValue != null) q.limit(this.limitValue);
        if (this.offsetValue != null) q.offset(this.offsetValue);

        return q;
    }

    private static Map<String, AloftParser.Property_valueContext> objectEntries(AloftParser.Object_literalContext obj) {
        LinkedHashMap<String, AloftParser.Property_valueContext> map = new LinkedHashMap<>();
        for (AloftParser.Object_entryContext e : obj.object_entry()) {
            String k = unquote(__.isset(e.property_name()) ? e.property_name().getText() : e.string().getText());
            map.put(k, e.property_value());
        }
        return map;
    }

    private static List<String> parseStringList(AloftParser.Property_valueContext val) {
        ArrayList<String> list = new ArrayList<>();
        if (__.isset(val.array())) {
            for (AloftParser.Property_valueContext item : val.array().property_value()) {
                String s = unquote(item.getText());
                if (!s.isBlank()) list.add(s);
            }
        } else {
            String s = unquote(val.getText());
            if (!s.isBlank()) list.add(s);
        }
        return list;
    }

    private static boolean parseBool(String raw, String propName, ContextContainer cc) throws CompilerException {
        String s = unquote(raw).toLowerCase(Locale.ROOT);
        if ("true".equals(s)) return true;
        if ("false".equals(s)) return false;
        cc.e("Property '" + propName + "' must be boolean (true or false), got '" + raw + "'.", CompilerException.ExceptionType.CRITICAL);
        return false;
    }

    private static String unquote(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    @Override
    public ArrayList<String> imports() { return null; }

    @Override
    public String extendsClassName() { return "_AloftQuery"; }

    @Override
    public String[] constructorArgs() { return new String[0]; }

    public static String getMethod() { return "query"; }
    public static Class<?> getContextClass() { return AloftParser.QueryContext.class; }
    public static Class<?> getObjectClass() { return _AloftQuery.class; }
}
