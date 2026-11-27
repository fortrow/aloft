package io.extendedweb.aloft.lib.model;

/**
 * Laravel Eloquent-inspired relationship metadata between Aloft models.
 */
public class AloftModelRelation {

    public enum RelationType {
        HAS_ONE,
        HAS_MANY,
        BELONGS_TO,
        BELONGS_TO_MANY
    }

    private final RelationType type;
    private final String name;
    private final String relatedModel;
    private final String foreignKey;
    private final String localKey;
    private final String pivotTable;

    public AloftModelRelation(RelationType type, String name, String relatedModel, String foreignKey, String localKey, String pivotTable) {
        this.type = type;
        this.name = name;
        this.relatedModel = relatedModel;
        this.foreignKey = foreignKey;
        this.localKey = (localKey == null || localKey.isBlank()) ? "id" : localKey;
        this.pivotTable = pivotTable;
    }

    public static AloftModelRelation hasOne(String ownerModel, String relatedModel) {
        String fk = AloftModelField.toSnakeCase(ownerModel) + "_id";
        String relName = Character.toLowerCase(relatedModel.charAt(0)) + relatedModel.substring(1);
        return new AloftModelRelation(RelationType.HAS_ONE, relName, relatedModel, fk, "id", null);
    }

    public static AloftModelRelation hasMany(String ownerModel, String relatedModel) {
        String fk = AloftModelField.toSnakeCase(ownerModel) + "_id";
        String relName = pluralizeLower(relatedModel);
        return new AloftModelRelation(RelationType.HAS_MANY, relName, relatedModel, fk, "id", null);
    }

    public static AloftModelRelation belongsTo(String relatedModel) {
        String fk = AloftModelField.toSnakeCase(relatedModel) + "_id";
        String relName = Character.toLowerCase(relatedModel.charAt(0)) + relatedModel.substring(1);
        return new AloftModelRelation(RelationType.BELONGS_TO, relName, relatedModel, fk, "id", null);
    }

    public static AloftModelRelation belongsToMany(String ownerModel, String relatedModel) {
        String a = AloftModelField.toSnakeCase(ownerModel);
        String b = AloftModelField.toSnakeCase(relatedModel);
        String pivot = a.compareTo(b) <= 0 ? (a + "_" + b) : (b + "_" + a);
        String relName = pluralizeLower(relatedModel);
        return new AloftModelRelation(RelationType.BELONGS_TO_MANY, relName, relatedModel, a + "_id", "id", pivot);
    }

    private static String pluralizeLower(String modelName) {
        if (modelName == null || modelName.isBlank()) return "";
        String lower = Character.toLowerCase(modelName.charAt(0)) + modelName.substring(1);
        if (lower.endsWith("y") && lower.length() > 1 && "aeiou".indexOf(lower.charAt(lower.length() - 2)) < 0) {
            return lower.substring(0, lower.length() - 1) + "ies";
        }
        if (lower.endsWith("s") || lower.endsWith("x") || lower.endsWith("z") || lower.endsWith("ch") || lower.endsWith("sh")) {
            return lower + "es";
        }
        return lower + "s";
    }

    public RelationType getType() { return type; }
    public String getName() { return name; }
    public String getRelatedModel() { return relatedModel; }
    public String getForeignKey() { return foreignKey; }
    public String getLocalKey() { return localKey; }
    public String getPivotTable() { return pivotTable; }
}
