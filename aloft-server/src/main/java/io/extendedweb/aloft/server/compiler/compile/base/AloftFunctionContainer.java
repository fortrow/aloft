package io.extendedweb.aloft.server.compiler.compile.base;

import io.extendedweb.aloft.lib.html.elements.js.JavaScriptObject;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.server.compiler.compile.base.functions.base.AloftFunctionObject;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftAccess;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftVariable;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.ArrayList;
import java.util.HashMap;

public class AloftFunctionContainer {

    private final AloftFunctionType type;
    private final boolean isArray;
    private final boolean isSlot;
    private final String callableTarget;
    private final String name;
    private final ArrayList<String> args;
    private final AloftParser.Function_curly_blockContext body;
    private final HashMap<String, AloftVariable> variables = new HashMap<>();
    private final AloftAccess.AloftAccessType access;
    private final AloftFunctionDivider divider;
    private final boolean backendUpdate;
    private final java.util.Set<String> referencedDomIds;
    private final java.util.Set<String> referencedIdentifiers;

    public AloftFunctionContainer(
            AloftFunctionType type,
            boolean isArray,
            AloftAccess.AloftAccessType access,
            String name,
            ArrayList<String> args,
            AloftParser.Function_curly_blockContext body,
            CompiledObjectsRegister register,
            AloftObject aloftObject
    ) {
        this(type, isArray, false, null, access, name, args, body, register, aloftObject);
    }

    public AloftFunctionContainer(
            AloftFunctionType type,
            boolean isArray,
            boolean isSlot,
            String callableTarget,
            AloftAccess.AloftAccessType access,
            String name,
            ArrayList<String> args,
            AloftParser.Function_curly_blockContext body,
            CompiledObjectsRegister register,
            AloftObject aloftObject
    ) {
        this.type = type;
        this.isArray = isArray;
        this.isSlot = isSlot;
        this.callableTarget = callableTarget;
        this.access = access;
        this.name = name;
        this.args = args;
        this.body = body;
        for (String arg : args) {
            if (arg != null) {
                variables.put(arg, new AloftVariable(AloftAccess.AloftAccessType.FUNCTION_ARG, arg, T.dynamic(), V.unset(), false, name));
            }
        }
        this.divider = (type == AloftFunctionType.UPDATE)
                ? new AloftFunctionDivider(true, body, variables, register, aloftObject)
                : new AloftFunctionDivider(body, variables, register, aloftObject);
        this.referencedDomIds = new java.util.LinkedHashSet<>();
        this.referencedIdentifiers = new java.util.LinkedHashSet<>();
        boolean[] hasInlineQuery = { false };
        walkBody(body, this.referencedDomIds, this.referencedIdentifiers, hasInlineQuery);
        this.backendUpdate = (type == AloftFunctionType.UPDATE) && detectBackendUpdate(hasInlineQuery[0], this.referencedIdentifiers, register);
    }

    private static void walkBody(org.antlr.v4.runtime.tree.ParseTree node,
                                 java.util.Set<String> domIds,
                                 java.util.Set<String> idents,
                                 boolean[] hasQuery) {
        if (node == null) return;
        if (node instanceof AloftParser.QueryContext) {
            hasQuery[0] = true;
            return;
        }
        if (node instanceof AloftParser.Html_elementContext he) {
            String raw = he.getText();
            if (raw != null && raw.startsWith("#")) domIds.add(raw.substring(1));
        } else if (node instanceof AloftParser.Var_nameContext vn) {
            idents.add(vn.getText());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            walkBody(node.getChild(i), domIds, idents, hasQuery);
        }
    }

    private static boolean detectBackendUpdate(boolean hasInlineQuery, java.util.Set<String> idents, CompiledObjectsRegister register) {
        if (hasInlineQuery) return true;
        if (register == null) return false;
        for (String id : idents) {
            if (register.hasModel(id) || register.hasQuery(id)) return true;
            var clazz = register.getClassObject(id);
            if (clazz != null && clazz.hasServerOnlyCode()) return true;
        }
        return false;
    }

    public boolean isBackendUpdate() { return isUpdate() && backendUpdate; }
    public boolean isFrontendUpdate() { return isUpdate() && !backendUpdate; }
    public boolean isStatic() {
        return access == AloftAccess.AloftAccessType.PUBLIC_STATIC
                || access == AloftAccess.AloftAccessType.PRIVATE_STATIC;
    }
    public boolean isStaticUpdate() { return isUpdate() && isStatic(); }
    public java.util.Set<String> getReferencedDomIds() { return java.util.Collections.unmodifiableSet(referencedDomIds); }
    public java.util.Set<String> getReferencedIdentifiers() { return java.util.Collections.unmodifiableSet(referencedIdentifiers); }

    public String getName() { return name; }
    public AloftFunctionType getType() { return type; }
    public boolean isArray() { return isArray; }
    public boolean isSlot() { return isSlot; }
    public boolean isUpdate() { return type == AloftFunctionType.UPDATE && !isSlot; }
    public boolean isCallable() { return type == AloftFunctionType.CALLABLE; }
    public String getCallableTarget() { return callableTarget; }
    public AloftAccess.AloftAccessType getAccess() { return access; }
    public ArrayList<String> getArgs() { return args; }
    public AloftParser.Function_curly_blockContext getBody() { return body; }

    public ArrayList<AloftFunctionObject> objects() { return null; }
    public JavaScriptObject[] js() { return null; }
    public AloftServerCode server() { return null; }

}
