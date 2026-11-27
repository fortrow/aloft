package io.extendedweb.aloft.server.compiler.compile.base;

import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.Collections;
import java.util.List;

/**
 * Compiled representation of a static-variable change callback:
 * {@code on User::name(next, prev) { ... }} (in components/pages) or
 * {@code on ::name(next, prev) { ... }} (in models/components/pages).
 */
public final class AloftStaticListener {

    private final String ownerName;
    private final String targetModel; // null when local ::field
    private final String fieldName;
    private final List<String> params;
    private final AloftParser.Function_curly_blockContext body;

    public AloftStaticListener(String ownerName, String targetModel, String fieldName,
                               List<String> params, AloftParser.Function_curly_blockContext body) {
        this.ownerName = ownerName;
        this.targetModel = targetModel;
        this.fieldName = fieldName;
        this.params = params == null ? Collections.emptyList() : Collections.unmodifiableList(params);
        this.body = body;
    }

    public String getOwnerName() { return ownerName; }
    public String getTargetModel() { return targetModel; }
    public String getFieldName() { return fieldName; }
    public String getTargetKey() {
        return (targetModel != null && !targetModel.isBlank()) ? (targetModel + "." + fieldName) : fieldName;
    }
    public List<String> getParams() { return params; }
    public AloftParser.Function_curly_blockContext getBody() { return body; }
}
