package io.extendedweb.aloft.lib.model;

import com.fortrow.jflux.db.supporting.TableSchema;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.t.FieldT;

import java.util.Locale;

/**
 * Metadata for a single field/column on a Laravel-inspired Aloft model.
 * Maps Aloft field declarations (type, required (*), private/hidden ((name)), column alias,
 * default value, primary key / auto-increment) to JFlux 1.2.1 {@link TableSchema}.
 */
public class AloftModelField {

    private String name;
    private String columnName;
    private String typeName = "string";
    private String sqlType = "varchar(255)";
    private T type;
    private FieldT field;

    private boolean hidden = false;
    private boolean required = false;
    private boolean staticField = false;
    private boolean primaryKey = false;
    private boolean autoIncrement = false;
    private boolean unique = false;
    private boolean indexed = false;
    private boolean nullable = true;
    private Object defaultValue = null;

    public AloftModelField() { }

    public AloftModelField(String name, String typeName) {
        this.name = name;
        this.columnName = toSnakeCase(name);
        setTypeName(typeName);
    }

    public AloftModelField(String name, String columnName, String typeName, T type) {
        this.name = name;
        this.columnName = (columnName != null && !columnName.isBlank()) ? columnName : toSnakeCase(name);
        this.type = type;
        setTypeName(typeName);
    }

    public static String toSnakeCase(String input) {
        if (input == null || input.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0 && input.charAt(i - 1) != '_' && !Character.isUpperCase(input.charAt(i - 1))) {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String mapTypeToSql(String aloftType) {
        if (aloftType == null || aloftType.isBlank()) return "varchar(255)";
        String norm = aloftType.trim().toLowerCase(Locale.ROOT);
        if (norm.startsWith("time")) return "varchar(32)";
        return switch (norm) {
            case "id" -> "integer";
            case "uuid" -> "varchar(40)";
            case "string", "str" -> "varchar(255)";
            case "text" -> "text";
            case "int", "integer" -> "integer";
            case "long", "bigint" -> "bigint";
            case "decimal", "float", "double", "number" -> "real";
            case "bool", "boolean" -> "integer";
            case "json", "map", "list", "dynamic" -> "text";
            default -> "varchar(255)";
        };
    }

    public TableSchema toTableSchema() {
        if (primaryKey && autoIncrement) {
            return new TableSchema(columnName, "integer", true, true, null);
        }
        String defaultSql = formatSqlDefault(defaultValue);
        if (primaryKey) {
            return new TableSchema(columnName, sqlType, false, true, defaultSql);
        }
        if (defaultSql != null) {
            return TableSchema.col(columnName, sqlType, nullable, defaultSql);
        }
        return TableSchema.col(columnName, sqlType, nullable);
    }

    private static String formatSqlDefault(Object value) {
        if (value == null) return null;
        if (value instanceof Boolean b) return b ? "1" : "0";
        if (value instanceof Number n) return String.valueOf(n);
        return "'" + String.valueOf(value).replace("'", "''") + "'";
    }

    public String getName() { return name; }
    public AloftModelField setName(String name) {
        this.name = name;
        if (this.columnName == null || this.columnName.isBlank()) {
            this.columnName = toSnakeCase(name);
        }
        return this;
    }

    public String getColumnName() { return columnName; }
    public AloftModelField setColumnName(String columnName) {
        if (columnName != null && !columnName.isBlank()) {
            this.columnName = columnName;
        }
        return this;
    }

    public String getTypeName() { return typeName; }
    public AloftModelField setTypeName(String typeName) {
        if (typeName != null && !typeName.isBlank()) {
            this.typeName = typeName.trim();
            this.sqlType = mapTypeToSql(this.typeName);
        }
        return this;
    }

    public String getSqlType() { return sqlType; }
    public AloftModelField setSqlType(String sqlType) {
        if (sqlType != null && !sqlType.isBlank()) this.sqlType = sqlType;
        return this;
    }

    public T getType() { return type; }
    public AloftModelField setType(T type) { this.type = type; return this; }

    public FieldT getField() { return field; }
    public AloftModelField setField(FieldT field) { this.field = field; return this; }

    public boolean isHidden() { return hidden; }
    public AloftModelField setHidden(boolean hidden) { this.hidden = hidden; return this; }

    public boolean isStatic() { return staticField; }
    public AloftModelField setStatic(boolean staticField) { this.staticField = staticField; return this; }

    public boolean isRequired() { return required; }
    public AloftModelField setRequired(boolean required) {
        this.required = required;
        if (required) this.nullable = false;
        return this;
    }

    public boolean isPrimaryKey() { return primaryKey; }
    public AloftModelField setPrimaryKey(boolean primaryKey) {
        this.primaryKey = primaryKey;
        if (primaryKey) this.nullable = false;
        return this;
    }

    public boolean isAutoIncrement() { return autoIncrement; }
    public AloftModelField setAutoIncrement(boolean autoIncrement) {
        this.autoIncrement = autoIncrement;
        if (autoIncrement) {
            this.primaryKey = true;
            this.nullable = false;
            this.sqlType = "integer";
        }
        return this;
    }

    public boolean isUnique() { return unique; }
    public AloftModelField setUnique(boolean unique) { this.unique = unique; return this; }

    public boolean isIndexed() { return indexed; }
    public AloftModelField setIndexed(boolean indexed) { this.indexed = indexed; return this; }

    public boolean isNullable() { return nullable; }
    public AloftModelField setNullable(boolean nullable) { this.nullable = nullable; return this; }

    public Object getDefaultValue() { return defaultValue; }
    public AloftModelField setDefaultValue(Object defaultValue) { this.defaultValue = defaultValue; return this; }
}
