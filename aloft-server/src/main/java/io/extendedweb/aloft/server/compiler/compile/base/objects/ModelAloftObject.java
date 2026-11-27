package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.t.BooleanT;
import io.extendedweb.aloft.lib.lang.types.t.DynamicT;
import io.extendedweb.aloft.lib.lang.types.t.NamedT;
import io.extendedweb.aloft.lib.lang.types.t.NumberT;
import io.extendedweb.aloft.lib.lang.types.t.StringT;
import io.extendedweb.aloft.lib.lang.types.t.TimeT;
import io.extendedweb.aloft.lib.model.AloftModelField;
import io.extendedweb.aloft.lib.model.AloftModelRelation;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compiles Laravel Eloquent-inspired {@code model} declarations:
 * <pre>
 * model User {
 *     table: "users"
 *     timestamps: true
 *     softDeletes: true
 *     fillable: ["name", "email", "role"]
 *     hidden: ["password"]
 *     hasMany: [Post, Comment]
 *     belongsTo: Organization
 *
 *     id int
 *     *name string
 *     *email string
 *     (password) string
 *     role string = "member"
 * }
 * </pre>
 */
public class ModelAloftObject extends AloftObject {

    private static final Set<String> ALLOWED_PROPERTIES = Set.of(
            "table", "primaryKey", "autoIncrement", "connection",
            "timestamps", "softDeletes",
            "fillable", "guarded", "hidden",
            "hasOne", "hasMany", "belongsTo", "belongsToMany"
    );

    // Declared without inline initializers because AloftObject.<init> calls compile() first
    private Db connection;
    private String tableName;
    private String primaryKey;
    private Boolean autoIncrement;
    private String explicitConnectionName;
    private boolean timestamps;
    private boolean softDeletes;
    private List<AloftModelField> modelFields;
    private List<String> fillable;
    private List<String> guarded;
    private List<String> hidden;
    private List<AloftModelRelation> relations;
    private List<QueryAloftObject> nestedQueries;
    private List<io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener> staticListeners;

    public ModelAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ModelAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.ModelContext modelCtx = root.get(index).model();
        if (!__.isset(modelCtx)) return null;
        return new ModelAloftObject(modelCtx, register, file);
    }

    public void linkConnection(Db db) {
        this.connection = db;
    }

    public Db getConnection() {
        return this.connection;
    }

    public String connectionName() {
        if (explicitConnectionName != null && !explicitConnectionName.isBlank()) return explicitConnectionName;
        if (getName() != null && getName().contains("@")) return getName().split("@")[1];
        return "default";
    }

    public String modelName() {
        if (getName() != null && getName().contains("@")) return getName().split("@")[0];
        return getName();
    }

    public String getTableName() {
        return (tableName != null && !tableName.isBlank()) ? tableName : _AloftModel.inferTableName(modelName());
    }

    public String getPrimaryKey() { return primaryKey != null ? primaryKey : "id"; }
    public boolean usesTimestamps() { return timestamps; }
    public boolean usesSoftDeletes() { return softDeletes; }
    public List<AloftModelField> getModelFields() { return modelFields == null ? Collections.emptyList() : Collections.unmodifiableList(modelFields); }
    public List<String> getStaticFieldNames() {
        if (modelFields == null) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (AloftModelField f : modelFields) {
            if (f.isStatic() && !f.isHidden()) out.add(f.getName());
        }
        return Collections.unmodifiableList(out);
    }
    public List<String> getFillable() { return fillable == null ? Collections.emptyList() : Collections.unmodifiableList(fillable); }
    public List<String> getGuarded() { return guarded == null ? Collections.emptyList() : Collections.unmodifiableList(guarded); }
    public List<String> getHidden() { return hidden == null ? Collections.emptyList() : Collections.unmodifiableList(hidden); }
    public List<AloftModelRelation> getRelations() { return relations == null ? Collections.emptyList() : Collections.unmodifiableList(relations); }
    public List<QueryAloftObject> getNestedQueries() { return nestedQueries == null ? Collections.emptyList() : Collections.unmodifiableList(nestedQueries); }
    public List<io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener> getStaticListeners() {
        return staticListeners == null ? Collections.emptyList() : Collections.unmodifiableList(staticListeners);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() {
        return false;
    }

    @Override
    public String namedVar() {
        return "model_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.primaryKey = "id";
        this.autoIncrement = null;
        this.timestamps = true;
        this.softDeletes = false;
        this.modelFields = new ArrayList<>();
        this.fillable = new ArrayList<>();
        this.guarded = new ArrayList<>();
        this.hidden = new ArrayList<>();
        this.relations = new ArrayList<>();
        this.nestedQueries = new ArrayList<>();
        this.staticListeners = new ArrayList<>();

        Set<String> seenProps = new HashSet<>();
        Set<String> seenFields = new HashSet<>();

        for (AloftParser.SyntaxContext item : syntax) {
            if (__.isset(item.property())) {
                parseModelProperty(item.property(), seenProps);
                continue;
            }
            if (__.isset(item.declare_variable())) {
                if (__.isset(item.declare_variable().query())) {
                    String assigned = extractFirstVarName(item.declare_variable().variable());
                    QueryAloftObject inlineQ = QueryAloftObject.fromInlineContext(
                            item.declare_variable().query(), register, file, assigned, modelName());
                    this.nestedQueries.add(inlineQ);
                } else {
                    parseModelField(item.declare_variable(), seenFields);
                }
                continue;
            }
            if (__.isset(item.query())) {
                QueryAloftObject qObj = QueryAloftObject.fromNestedContext(item.query(), register, file, modelName());
                this.nestedQueries.add(qObj);
                continue;
            }
            if (__.isset(item.static_listener())) {
                AloftParser.Static_listenerContext sl = item.static_listener();
                List<AloftParser.Var_nameContext> vns = sl.var_name();
                String targetModel = vns.size() >= 2 ? vns.get(0).getText() : modelName();
                String fieldName = vns.size() >= 2 ? vns.get(1).getText() : vns.get(0).getText();
                List<String> params = new ArrayList<>();
                if (__.isset(sl.var_args()) && __.isset(sl.var_args().param_decl_items())) {
                    for (AloftParser.Param_declContext pd : sl.var_args().param_decl_items().param_decl()) {
                        params.add(__.isset(pd.var_name()) ? pd.var_name().getText() : pd.html_element().getText());
                    }
                }
                this.staticListeners.add(new io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener(
                        modelName(), targetModel, fieldName, params, sl.function_curly_block()));
                continue;
            }
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        if (this.queries == null) this.queries = new ArrayList<>();
        this.queries.addAll(this.nestedQueries);

        ContextContainer cc = new ContextContainer(ctx, file);
        register.register(ModelAloftObject.class, this, cc);
        register.registerModel(this, cc);
    }

    private void parseModelProperty(AloftParser.PropertyContext prop, Set<String> seenProps) throws CompilerException {
        String key = prop.property_name().getText();
        ContextContainer cc = new ContextContainer(prop, file);
        if (!ALLOWED_PROPERTIES.contains(key)) {
            cc.e("Unknown property '" + key + "' in model '" + modelName() + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        if (!seenProps.add(key)) {
            cc.e("Duplicate property '" + key + "' in model '" + modelName() + "'.", CompilerException.ExceptionType.CRITICAL);
        }

        AloftParser.Property_valueContext val = prop.property_value();
        switch (key) {
            case "table" -> this.tableName = unquote(val.getText());
            case "primaryKey" -> this.primaryKey = unquote(val.getText());
            case "connection" -> this.explicitConnectionName = unquote(val.getText());
            case "autoIncrement" -> this.autoIncrement = parseBool(val.getText(), key, cc);
            case "timestamps" -> this.timestamps = parseBool(val.getText(), key, cc);
            case "softDeletes" -> this.softDeletes = parseBool(val.getText(), key, cc);
            case "fillable" -> this.fillable.addAll(parseStringList(val));
            case "guarded" -> this.guarded.addAll(parseStringList(val));
            case "hidden" -> this.hidden.addAll(parseStringList(val));
            case "hasOne" -> {
                for (String target : parseStringList(val)) {
                    this.relations.add(AloftModelRelation.hasOne(modelName(), target));
                }
            }
            case "hasMany" -> {
                for (String target : parseStringList(val)) {
                    this.relations.add(AloftModelRelation.hasMany(modelName(), target));
                }
            }
            case "belongsTo" -> {
                for (String target : parseStringList(val)) {
                    this.relations.add(AloftModelRelation.belongsTo(target));
                }
            }
            case "belongsToMany" -> {
                for (String target : parseStringList(val)) {
                    this.relations.add(AloftModelRelation.belongsToMany(modelName(), target));
                }
            }
            default -> { }
        }
    }

    private void parseModelField(AloftParser.Declare_variableContext decl, Set<String> seenFields) throws CompilerException {
        AloftParser.VariableContext varCtx = decl.variable();
        if (!__.isset(varCtx)) return;

        boolean isPrivate = __.isset(varCtx.private_named_multiple());
        AloftParser.Var_accessContext accessCtx = isPrivate ? varCtx.private_named_multiple().var_access() : varCtx.var_access();
        boolean isRequired = __.isset(accessCtx) && __.isset(accessCtx.required_field());
        boolean isStatic = __.isset(accessCtx) && __.isset(accessCtx.static_field());

        AloftParser.Var_namesContext namesCtx = isPrivate ? varCtx.private_named_multiple().var_names() : varCtx.var_names();
        if (!__.isset(namesCtx)) return;

        String explicitAlias = __.isset(varCtx.column_alias()) ? varCtx.column_alias().getText() : null;
        String typeName = __.isset(varCtx.var_type()) ? varCtx.var_type().getText() : "string";
        T fieldT = resolveType(typeName);
        Object defaultVal = extractDefaultValue(decl);

        List<AloftParser.Var_nameContext> names = namesCtx.var_name();
        for (int i = 0; i < names.size(); i++) {
            String fieldName = names.get(i).getText();
            if (!seenFields.add(fieldName)) {
                new ContextContainer(decl, file).e(
                        "Duplicate field '" + fieldName + "' in model '" + modelName() + "'.",
                        CompilerException.ExceptionType.CRITICAL);
            }
            String colName = (names.size() == 1 && explicitAlias != null && !explicitAlias.isBlank())
                    ? explicitAlias
                    : AloftModelField.toSnakeCase(fieldName);

            AloftModelField field = new AloftModelField(fieldName, colName, typeName, fieldT);
            field.setRequired(isRequired);
            field.setStatic(isStatic);
            field.setHidden(isPrivate);
            if (defaultVal != null) field.setDefaultValue(defaultVal);

            if (colName.equals(this.primaryKey) || fieldName.equals(this.primaryKey)) {
                field.setPrimaryKey(true);
                boolean isIntPk = typeName.equalsIgnoreCase("id")
                        || typeName.equalsIgnoreCase("int")
                        || typeName.equalsIgnoreCase("integer");
                field.setAutoIncrement(this.autoIncrement != null ? this.autoIncrement : isIntPk);
            }

            this.modelFields.add(field);
        }
    }

    /**
     * Builds an executable Laravel-inspired {@link _AloftModel} runtime instance.
     */
    public _AloftModel buildModel() {
        return buildModel(this.connection);
    }

    public _AloftModel buildModel(Db db) {
        _AloftModel model = new _AloftModel(modelName(), connectionName());
        model.setTableName(getTableName());
        model.setPrimaryKey(getPrimaryKey());
        if (this.autoIncrement != null) model.setAutoIncrementing(this.autoIncrement);
        model.setTimestamps(this.timestamps);
        model.setSoftDeletes(this.softDeletes);

        if (this.modelFields != null) {
            for (AloftModelField f : this.modelFields) {
                model.addField(f);
            }
        }
        if (this.fillable != null && !this.fillable.isEmpty()) {
            model.setFillable(this.fillable);
        }
        if (this.guarded != null && !this.guarded.isEmpty()) {
            model.setGuarded(this.guarded);
        }
        if (this.hidden != null && !this.hidden.isEmpty()) {
            model.setHidden(this.hidden);
        }
        if (this.relations != null) {
            for (AloftModelRelation rel : this.relations) {
                model.addRelation(rel);
            }
        }
        if (db != null) {
            model.on(db);
        }
        return model;
    }

    private static String extractFirstVarName(AloftParser.VariableContext varCtx) {
        if (!__.isset(varCtx)) return null;
        AloftParser.Var_namesContext names = __.isset(varCtx.private_named_multiple())
                ? varCtx.private_named_multiple().var_names()
                : varCtx.var_names();
        if (__.isset(names) && !names.var_name().isEmpty()) {
            return names.var_name(0).getText();
        }
        return null;
    }

    private static Object extractDefaultValue(AloftParser.Declare_variableContext decl) {
        if (__.isset(decl.expression())) {
            return parseLiteralText(decl.expression().getText());
        }
        return null;
    }

    static Object parseLiteralText(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "null".equals(trimmed)) return null;
        if ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) || (trimmed.startsWith("'") && trimmed.endsWith("'"))) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        if ("true".equalsIgnoreCase(trimmed)) return Boolean.TRUE;
        if ("false".equalsIgnoreCase(trimmed)) return Boolean.FALSE;
        try {
            if (trimmed.contains(".")) return Double.parseDouble(trimmed);
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException ignored) {
            return trimmed;
        }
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
        cc.e("Property '" + propName + "' must be a boolean (true or false), got '" + raw + "'.",
                CompilerException.ExceptionType.CRITICAL);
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

    private static T resolveType(String typeName) {
        String norm = typeName == null ? "string" : typeName.trim().toLowerCase(Locale.ROOT);
        if (norm.startsWith("time")) return new TimeT();
        return switch (norm) {
            case "string", "str", "text", "uuid" -> new StringT();
            case "int", "integer", "id", "long", "bigint", "decimal", "float", "double", "number" -> new NumberT();
            case "bool", "boolean" -> new BooleanT();
            case "dynamic", "json", "map", "list" -> new DynamicT();
            default -> new NamedT();
        };
    }

    @Override
    public ArrayList<String> imports() { return null; }

    @Override
    public String extendsClassName() { return "_AloftModel"; }

    @Override
    public String[] constructorArgs() { return new String[0]; }

    public static String getMethod() { return "model"; }
    public static Class<?> getContextClass() { return AloftParser.ModelContext.class; }
    public static Class<?> getObjectClass() { return _AloftModel.class; }
}
