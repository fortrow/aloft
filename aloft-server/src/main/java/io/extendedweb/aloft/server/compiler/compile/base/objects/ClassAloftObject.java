package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObjectProperty;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Compiles Aloft {@code class} declarations.
 *
 * <p>Classes in Aloft are always universal by default — there are no {@code server}, {@code client},
 * or {@code universal} modifiers. Instead, the compiler inspects what the class does and where it is
 * referenced: if a class is needed on the frontend (referenced by a component/page/element or using
 * DOM selectors) and contains frontend-compatible code, the server automatically transpiles and serves
 * it in the client JavaScript bundle.
 */
public class ClassAloftObject extends AloftObject {

    // Declared without inline initializers because AloftObject.<init> calls compile() first
    private Db connection;
    private String parentClassName;
    private boolean hasServerOnlyCode;
    private boolean usesFrontendFeatures;
    private Set<String> referencedIdentifiers;
    private List<AloftFunctionContainer> attachedFunctions;

    public ClassAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ClassAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.Class_declContext classCtx = root.get(index).class_decl();
        if (!__.isset(classCtx)) return null;
        return new ClassAloftObject(classCtx, register, file);
    }

    public String getParentClassName() { return parentClassName; }

    /**
     * True when this class contains server-only constructs such as database {@code query} blocks.
     */
    public boolean hasServerOnlyCode() { return hasServerOnlyCode; }

    /**
     * True when this class directly references browser/DOM elements (e.g. {@code #input-email}).
     */
    public boolean usesFrontendFeatures() { return usesFrontendFeatures; }

    /**
     * True when this class can be served to the browser in JavaScript.
     * Pure universal classes are eligible; classes containing raw server-only database
     * queries are kept strictly server-side.
     */
    public boolean isFrontendEligible() {
        return !hasServerOnlyCode;
    }

    public Set<String> getReferencedIdentifiers() {
        return referencedIdentifiers == null ? Collections.emptySet() : Collections.unmodifiableSet(referencedIdentifiers);
    }

    public void attachFunction(AloftFunctionContainer fn) {
        if (fn != null) this.attachedFunctions.add(fn);
    }

    public List<AloftFunctionContainer> getAttachedFunctions() {
        return attachedFunctions == null ? Collections.emptyList() : Collections.unmodifiableList(attachedFunctions);
    }

    public List<AloftFunctionContainer> getFunctionContainers() {
        return functions == null ? Collections.emptyList() : Collections.unmodifiableList(functions);
    }

    public void linkConnection(Db object) { this.connection = object; }
    public Db getConnection() { return this.connection; }

    public String connectionName() {
        if (getName() != null && getName().contains("@")) return getName().split("@")[1];
        return "default";
    }

    public String modelName() {
        if (getName() != null && getName().contains("@")) return getName().split("@")[0];
        return getName();
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() { return false; }

    @Override
    public String namedVar() { return "var_name"; }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.parentClassName = null;
        this.hasServerOnlyCode = false;
        this.usesFrontendFeatures = false;
        this.referencedIdentifiers = new LinkedHashSet<>();
        this.attachedFunctions = new ArrayList<>();

        if (ctx instanceof AloftParser.Class_declContext classCtx) {
            if (classCtx.var_name().size() > 1) {
                this.parentClassName = classCtx.var_name(1).getText();
            }
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseQueries(syntax, register);

        analyzeCapabilities(syntax);

        ContextContainer cc = new ContextContainer(ctx, file);
        register.register(ClassAloftObject.class, this, cc);
        register.registerClass(this, cc);
    }

    private void analyzeCapabilities(List<AloftParser.SyntaxContext> syntax) {
        if (this.queries != null && !this.queries.isEmpty()) {
            this.hasServerOnlyCode = true;
        }
        if (this.parentClassName != null) {
            this.referencedIdentifiers.add(this.parentClassName);
        }
        walkForAnalysis(this.ctx);
    }

    private void walkForAnalysis(ParseTree node) {
        if (node == null) return;
        if (node instanceof AloftParser.QueryContext) {
            this.hasServerOnlyCode = true;
            return;
        }
        if (node instanceof AloftParser.Html_elementContext) {
            this.usesFrontendFeatures = true;
        }
        if (node instanceof AloftParser.NewExprContext newExpr && __.isset(newExpr.var_name())) {
            this.referencedIdentifiers.add(newExpr.var_name().getText());
        } else if (node instanceof AloftParser.Var_nameContext vn) {
            this.referencedIdentifiers.add(vn.getText());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            walkForAnalysis(node.getChild(i));
        }
    }

    // ------------------------------------------------------------------------
    // Automatic Frontend JavaScript Transpiler
    // ------------------------------------------------------------------------

    /**
     * Transpiles this universal Aloft class into an ES6 JavaScript {@code class} declaration
     * so the server can serve it automatically when referenced by frontend code.
     */
    public String toJavaScript() {
        if (!(ctx instanceof AloftParser.Class_declContext classCtx)) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("class ").append(getName());
        if (parentClassName != null && !parentClassName.isBlank()) {
            sb.append(" extends ").append(parentClassName);
        }
        sb.append(" {\n");

        List<AloftParser.SyntaxContext> body = classCtx.curly_block().syntax();
        List<String> instanceFieldInits = new ArrayList<>();
        AloftParser.ConstructorContext ctorCtx = null;

        // 1. Collect static fields, instance field initializers, and constructor
        for (AloftParser.SyntaxContext stmt : body) {
            if (__.isset(stmt.declare_variable())) {
                emitFieldDecl(stmt.declare_variable(), sb, instanceFieldInits);
            } else if (__.isset(stmt.constructor())) {
                ctorCtx = stmt.constructor();
            }
        }

        // 2. Emit constructor
        if (ctorCtx != null) {
            sb.append("  constructor(").append(emitParamList(ctorCtx.var_args())).append(") {\n");
            if (parentClassName != null && !parentClassName.isBlank()) {
                sb.append("    super();\n");
            }
            for (String init : instanceFieldInits) {
                sb.append("    ").append(init).append("\n");
            }
            emitFunctionBody(ctorCtx.function_curly_block(), sb, "    ");
            sb.append("  }\n");
        } else if (!instanceFieldInits.isEmpty()) {
            sb.append("  constructor() {\n");
            if (parentClassName != null && !parentClassName.isBlank()) {
                sb.append("    super();\n");
            }
            for (String init : instanceFieldInits) {
                sb.append("    ").append(init).append("\n");
            }
            sb.append("  }\n");
        }

        // 3. Emit methods (callable methods become async fetch RPC stubs; universal methods transpile directly)
        for (AloftParser.SyntaxContext stmt : body) {
            if (__.isset(stmt.function())) {
                emitMethod(stmt.function(), sb);
            }
        }

        sb.append("}\n");
        return sb.toString();
    }

    private void emitFieldDecl(AloftParser.Declare_variableContext decl, StringBuilder sb, List<String> instanceInits) {
        if (__.isset(decl.query())) return; // Never leak server-only queries
        AloftParser.VariableContext varCtx = decl.variable();
        if (!__.isset(varCtx)) return;

        boolean isPrivate = __.isset(varCtx.private_named_multiple());
        AloftParser.Var_accessContext accessCtx = isPrivate ? varCtx.private_named_multiple().var_access() : varCtx.var_access();
        boolean isStatic = __.isset(accessCtx) && __.isset(accessCtx.static_field());
        AloftParser.Var_namesContext namesCtx = isPrivate ? varCtx.private_named_multiple().var_names() : varCtx.var_names();
        if (!__.isset(namesCtx)) return;

        String initExpr = "null";
        if (__.isset(decl.expression())) initExpr = emitExpr(decl.expression());
        else if (__.isset(decl.array())) initExpr = emitArray(decl.array());
        else if (__.isset(decl.object_literal())) initExpr = emitObjectLiteral(decl.object_literal());

        for (AloftParser.Var_nameContext vn : namesCtx.var_name()) {
            String fieldName = vn.getText();
            if (isStatic) {
                sb.append("  static ").append(fieldName).append(" = ").append(initExpr).append(";\n");
            } else {
                instanceInits.add("this." + fieldName + " = " + initExpr + ";");
            }
        }
    }

    private void emitMethod(AloftParser.FunctionContext fnCtx, StringBuilder sb) {
        AloftParser.Function_declarationContext decl = fnCtx.function_declaration();
        if (!__.isset(decl)) return;
        boolean isStatic = __.isset(decl.STATIC_ACCESS());
        boolean isCallableMethod = __.isset(decl.function_types()) && __.isset(decl.function_types().callable_return_type());

        AloftParser.Name_declarationContext nameDecl = decl.name_declaration();
        String methodName = __.isset(nameDecl.private_named())
                ? nameDecl.private_named().var_name().getText()
                : nameDecl.var_name().getText();

        String params = emitParamList(decl.var_args());
        if (isCallableMethod) {
            sb.append("  ").append(isStatic ? "static " : "").append("async ").append(methodName)
                    .append("(").append(params).append(") {\n");
            sb.append("    const res = await fetch('/__aloft/call/").append(getName()).append("/").append(methodName)
                    .append("', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify([")
                    .append(emitParamNamesOnly(decl.var_args())).append("]) });\n");
            sb.append("    return res.json();\n");
            sb.append("  }\n");
            return;
        }

        sb.append("  ").append(isStatic ? "static " : "").append(methodName)
                .append("(").append(params).append(") {\n");
        emitFunctionBody(fnCtx.function_curly_block(), sb, "    ");
        sb.append("  }\n");
    }

    private String emitParamList(AloftParser.Var_argsContext argsCtx) {
        if (!__.isset(argsCtx) || !__.isset(argsCtx.param_decl_items())) return "";
        List<String> parts = new ArrayList<>();
        for (AloftParser.Param_declContext p : argsCtx.param_decl_items().param_decl()) {
            String pName = __.isset(p.var_name()) ? p.var_name().getText() : sanitizeHtmlParam(p.html_element().getText());
            if (__.isset(p.expression())) {
                parts.add(pName + " = " + emitExpr(p.expression()));
            } else {
                parts.add(pName);
            }
        }
        if (__.isset(argsCtx.param_decl_items().rest_param())) {
            parts.add("..." + argsCtx.param_decl_items().rest_param().var_name().getText());
        }
        return String.join(", ", parts);
    }

    private String emitParamNamesOnly(AloftParser.Var_argsContext argsCtx) {
        if (!__.isset(argsCtx) || !__.isset(argsCtx.param_decl_items())) return "";
        List<String> parts = new ArrayList<>();
        for (AloftParser.Param_declContext p : argsCtx.param_decl_items().param_decl()) {
            parts.add(__.isset(p.var_name()) ? p.var_name().getText() : sanitizeHtmlParam(p.html_element().getText()));
        }
        if (__.isset(argsCtx.param_decl_items().rest_param())) {
            parts.add("..." + argsCtx.param_decl_items().rest_param().var_name().getText());
        }
        return String.join(", ", parts);
    }

    private static String sanitizeHtmlParam(String raw) {
        return raw.replace("#", "").replace("-", "_");
    }

    private void emitFunctionBody(AloftParser.Function_curly_blockContext block, StringBuilder sb, String indent) {
        emitFunctionBody(block, sb, indent, Collections.emptyMap(), Collections.emptySet());
    }

    public static void emitFunctionBody(
            AloftParser.Function_curly_blockContext block,
            StringBuilder sb,
            String indent,
            java.util.Map<String, String> localCallables,
            Set<String> callableClasses
    ) {
        if (!__.isset(block)) return;
        for (AloftParser.Function_syntaxContext fs : block.function_syntax()) {
            if (__.isset(fs.return_statement())) {
                AloftParser.Return_statementContext ret = fs.return_statement();
                if (__.isset(ret.expression())) {
                    sb.append(indent).append("return ").append(emitExprStatic(ret.expression(), localCallables, callableClasses)).append(";\n");
                } else if (__.isset(ret.component_tree())) {
                    sb.append(indent).append("return ").append(emitComponentTreeCallStatic(ret.component_tree(), localCallables, callableClasses)).append(";\n");
                } else if (__.isset(ret.object_literal())) {
                    sb.append(indent).append("return ").append(emitObjectLiteralStatic(ret.object_literal(), localCallables, callableClasses)).append(";\n");
                } else if (__.isset(ret.array())) {
                    sb.append(indent).append("return ").append(emitArrayStatic(ret.array(), localCallables, callableClasses)).append(";\n");
                } else {
                    sb.append(indent).append("return;\n");
                }
            } else if (__.isset(fs.declare_variable())) {
                AloftParser.Declare_variableContext dv = fs.declare_variable();
                if (__.isset(dv.query())) continue;
                AloftParser.Var_namesContext names = __.isset(dv.variable().private_named_multiple())
                        ? dv.variable().private_named_multiple().var_names()
                        : dv.variable().var_names();
                String val = __.isset(dv.expression()) ? emitExprStatic(dv.expression(), localCallables, callableClasses)
                        : (__.isset(dv.component_tree()) ? emitComponentTreeCallStatic(dv.component_tree(), localCallables, callableClasses)
                        : (__.isset(dv.object_literal()) ? emitObjectLiteralStatic(dv.object_literal(), localCallables, callableClasses)
                        : (__.isset(dv.array()) ? emitArrayStatic(dv.array(), localCallables, callableClasses) : "undefined")));
                for (AloftParser.Var_nameContext vn : names.var_name()) {
                    sb.append(indent).append("let ").append(vn.getText()).append(" = ").append(val).append(";\n");
                }
            } else if (__.isset(fs.assign_variable())) {
                AloftParser.Assign_variableContext av = fs.assign_variable();
                if (__.isset(av.query())) continue;
                String lhs = av.assignable().getText().replace("->", ".");
                if (lhs.startsWith("#")) {
                    int dot = lhs.indexOf('.');
                    if (dot > 1) {
                        lhs = "document.getElementById('" + lhs.substring(1, dot) + "')" + lhs.substring(dot);
                    } else {
                        lhs = "document.getElementById('" + lhs.substring(1) + "')";
                    }
                }
                String op = av.assign_op().getText();
                String rhs = __.isset(av.expression()) ? emitExprStatic(av.expression(), localCallables, callableClasses)
                        : (__.isset(av.component_tree()) ? emitComponentTreeCallStatic(av.component_tree(), localCallables, callableClasses)
                        : (__.isset(av.object_literal()) ? emitObjectLiteralStatic(av.object_literal(), localCallables, callableClasses)
                        : (__.isset(av.array()) ? emitArrayStatic(av.array(), localCallables, callableClasses) : "undefined")));
                sb.append(indent).append(lhs).append(" ").append(op).append(" ").append(rhs).append(";\n");
            } else if (__.isset(fs.if_statement())) {
                emitIfStatic(fs.if_statement(), sb, indent, localCallables, callableClasses);
            } else if (__.isset(fs.loop_statement())) {
                emitLoopStatic(fs.loop_statement(), sb, indent, localCallables, callableClasses);
            } else if (__.isset(fs.break_statement())) {
                sb.append(indent).append("break;\n");
            } else if (__.isset(fs.continue_statement())) {
                sb.append(indent).append("continue;\n");
            } else if (__.isset(fs.goto_statement())) {
                AloftParser.Goto_statementContext gt = fs.goto_statement();
                String target;
                if (__.isset(gt.expression())) {
                    target = emitExprStatic(gt.expression(), localCallables, callableClasses);
                } else if (__.isset(gt.string())) {
                    target = gt.string().getText();
                } else {
                    target = "'" + gt.getChild(1).getText().replace("'", "\\'") + "'";
                }
                sb.append(indent).append("await (window.Aloft && window.Aloft.router ? window.Aloft.router.push(").append(target).append(") : (window.location.href = ").append(target).append("));\n");
            } else if (__.isset(fs.expression_statement())) {
                sb.append(indent).append(emitExprStatic(fs.expression_statement().expression(), localCallables, callableClasses)).append(";\n");
            }
        }
    }

    private static void emitIfStatic(AloftParser.If_statementContext ifCtx, StringBuilder sb, String indent,
                                     java.util.Map<String, String> localCallables, Set<String> callableClasses) {
        List<AloftParser.Condition_exprContext> conds = ifCtx.condition_expr();
        List<AloftParser.Function_curly_blockContext> blocks = ifCtx.function_curly_block();
        for (int i = 0; i < conds.size(); i++) {
            sb.append(indent).append(i == 0 ? "if (" : "} else if (")
                    .append(emitExprStatic(conds.get(i).expression(), localCallables, callableClasses)).append(") {\n");
            emitFunctionBody(blocks.get(i), sb, indent + "  ", localCallables, callableClasses);
        }
        if (blocks.size() > conds.size()) {
            sb.append(indent).append("} else {\n");
            emitFunctionBody(blocks.get(blocks.size() - 1), sb, indent + "  ", localCallables, callableClasses);
        }
        sb.append(indent).append("}\n");
    }

    private static void emitLoopStatic(AloftParser.Loop_statementContext loopCtx, StringBuilder sb, String indent,
                                       java.util.Map<String, String> localCallables, Set<String> callableClasses) {
        if (__.isset(loopCtx.THROUGH_KEYWORD())) {
            String iterable = emitExprStatic(loopCtx.expression(), localCallables, callableClasses);
            String varName = loopCtx.var_name().getText();
            sb.append(indent).append("for (const ").append(varName).append(" of ").append(iterable).append(") {\n");
            emitFunctionBody(loopCtx.function_curly_block(), sb, indent + "  ", localCallables, callableClasses);
            sb.append(indent).append("}\n");
        } else if (__.isset(loopCtx.WHILE_KEYWORD()) || __.isset(loopCtx.UNTIL_KEYWORD())) {
            sb.append(indent).append("while (").append(emitExprStatic(loopCtx.condition_expr().expression(), localCallables, callableClasses)).append(") {\n");
            emitFunctionBody(loopCtx.function_curly_block(), sb, indent + "  ", localCallables, callableClasses);
            sb.append(indent).append("}\n");
        }
    }

    private String emitExpr(AloftParser.ExpressionContext ctx) {
        return emitExprStatic(ctx, Collections.emptyMap(), Collections.emptySet());
    }

    public static String emitExprStatic(AloftParser.ExpressionContext ctx,
                                        java.util.Map<String, String> localCallables,
                                        Set<String> callableClasses) {
        if (ctx == null) return "undefined";
        if (ctx instanceof AloftParser.PrimaryExprContext p) {
            return emitPrimaryStatic(p.primary(), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.CallExprContext c) {
            List<String> args = new ArrayList<>();
            if (__.isset(c.arg_list())) {
                for (AloftParser.Arg_itemContext item : c.arg_list().arg_item()) {
                    if (__.isset(item.VARIABLE_ARGS())) {
                        args.add("..." + emitExprStatic(item.expression(), localCallables, callableClasses));
                    } else if (__.isset(item.object_literal())) {
                        args.add(emitObjectLiteralStatic(item.object_literal(), localCallables, callableClasses));
                    } else if (__.isset(item.expression())) {
                        args.add(emitExprStatic(item.expression(), localCallables, callableClasses));
                    } else {
                        args.add(item.getText());
                    }
                }
            }
            String argList = String.join(", ", args);
            // Rewrite RPC calls, Math extensions, and native UI/slot/stdlib functions
            if (c.expression() instanceof AloftParser.MemberExprContext m) {
                String recv = m.expression().getText();
                String fnName = m.var_name().getText();
                if ("Math".equals(recv)) {
                    String a0 = args.size() > 0 ? args.get(0) : "0";
                    String a1 = args.size() > 1 ? args.get(1) : "0";
                    String a2 = args.size() > 2 ? args.get(2) : "0";
                    if ("clamp".equals(fnName)) return "Math.min(Math.max((" + a0 + "), (" + a1 + ")), (" + a2 + "))";
                    if ("lerp".equals(fnName)) return "((" + a0 + ") + ((" + a1 + ") - (" + a0 + ")) * (" + a2 + "))";
                    if ("randomInt".equals(fnName)) return "(Math.floor(Math.random() * ((" + a1 + ") - (" + a0 + ") + 1)) + (" + a0 + "))";
                    if ("toRadians".equals(fnName)) return "((" + a0 + ") * Math.PI / 180)";
                    if ("toDegrees".equals(fnName)) return "((" + a0 + ") * 180 / Math.PI)";
                    return "Math." + fnName + "(" + argList + ")";
                }
                if ("this".equals(recv) && localCallables != null && localCallables.containsKey(fnName)) {
                    String target = localCallables.get(fnName);
                    return "(await window.__aloft.call('" + target + "', '" + fnName + "', [" + argList + "]))";
                }
                if (callableClasses != null && callableClasses.contains(recv)) {
                    return "(await window.__aloft.call('" + recv + "', '" + fnName + "', [" + argList + "]))";
                }
            } else if (c.expression() instanceof AloftParser.StaticMemberExprContext sm) {
                String recv = sm.expression().getText();
                String fnName = sm.var_name().getText();
                if (callableClasses != null && callableClasses.contains(recv)) {
                    return "(await window.__aloft.call('" + recv + "', '" + fnName + "', [" + argList + "]))";
                }
            } else if (c.expression() instanceof AloftParser.PrimaryExprContext p && __.isset(p.primary().var_name())) {
                String fnName = p.primary().var_name().getText();
                switch (fnName) {
                    case "mount": return "(await window.Aloft.mount(" + argList + "))";
                    case "unmount": return "window.Aloft.unmount(" + argList + ")";
                    case "setSlot": return "(await window.Aloft.setSlot(" + argList + "))";
                    case "clearSlot": return "window.Aloft.clearSlot(" + argList + ")";
                    case "navigate", "redirect": return "(await window.Aloft.router.push(" + argList + "))";
                    case "back": return "window.history.back()";
                    case "reload": return "window.location.reload()";
                    case "commit": return "window.Aloft.store.commit(" + argList + ")";
                    case "cacheState", "persistState": return "window.Aloft.store.persist(" + argList + ")";
                    case "setState": return "window.Aloft.store.set(" + argList + ")";
                    case "getState": return "window.Aloft.store.get(" + argList + ")";
                    case "setTitle": return "(document.title = String(" + (args.isEmpty() ? "''" : args.get(0)) + "))";
                    case "show", "hide", "toggle", "focus", "scrollTo", "setAttr", "addClass", "removeClass", "toast", "notify":
                        return "window.Aloft.ui." + fnName + "(" + argList + ")";
                    case "len", "str", "trim", "lower", "upper", "replace", "split", "join",
                         "startsWith", "endsWith", "contains", "substr", "indexOf", "toFixed",
                         "push", "pop", "slice", "keys", "values", "merge", "range", "reverse", "sort",
                         "jsonEncode", "jsonDecode", "now", "isoNow", "log", "print":
                        return "window.Aloft.fn." + fnName + "(" + argList + ")";
                    default:
                        if (localCallables != null && localCallables.containsKey(fnName)) {
                            String target = localCallables.get(fnName);
                            return "(await window.__aloft.call('" + target + "', '" + fnName + "', [" + argList + "]))";
                        }
                }
            }
            return emitExprStatic(c.expression(), localCallables, callableClasses) + "(" + argList + ")";
        }
        if (ctx instanceof AloftParser.IndexExprContext idx) {
            return emitExprStatic(idx.expression(0), localCallables, callableClasses) + "[" + emitExprStatic(idx.expression(1), localCallables, callableClasses) + "]";
        }
        if (ctx instanceof AloftParser.MemberExprContext m) {
            if ("Math".equals(m.expression().getText()) && "TAU".equals(m.var_name().getText())) {
                return "(Math.PI * 2)";
            }
            return emitExprStatic(m.expression(), localCallables, callableClasses) + "." + m.var_name().getText();
        }
        if (ctx instanceof AloftParser.StaticMemberExprContext sm) {
            return emitExprStatic(sm.expression(), localCallables, callableClasses) + "." + sm.var_name().getText();
        }
        if (ctx instanceof AloftParser.PostfixExprContext post) {
            return emitExprStatic(post.expression(), localCallables, callableClasses) + post.getChild(1).getText();
        }
        if (ctx instanceof AloftParser.UnaryExprContext un) {
            return un.getChild(0).getText() + emitExprStatic(un.expression(), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.IssetCallExprContext isc) {
            String target = emitExprStatic(isc.expression(), localCallables, callableClasses);
            boolean negated = __.isset(isc.NOT());
            if (__.isset(isc.ISSET_KEYWORD())) {
                return negated ? ("(" + target + " === null || " + target + " === undefined)")
                        : ("(" + target + " !== null && " + target + " !== undefined)");
            } else {
                String emptyCheck = "(" + target + " === null || " + target + " === undefined || " + target + " === '' || (Array.isArray(" + target + ") && " + target + ".length === 0))";
                return negated ? ("!" + emptyCheck) : emptyCheck;
            }
        }
        if (ctx instanceof AloftParser.PostfixIssetExprContext pis) {
            String target = emitExprStatic(pis.expression(), localCallables, callableClasses);
            boolean negated = __.isset(pis.NOT());
            if (__.isset(pis.ISSET_KEYWORD())) {
                return negated ? ("(" + target + " === null || " + target + " === undefined)")
                        : ("(" + target + " !== null && " + target + " !== undefined)");
            } else {
                String emptyCheck = "(" + target + " === null || " + target + " === undefined || " + target + " === '')";
                return negated ? ("!" + emptyCheck) : emptyCheck;
            }
        }
        if (ctx instanceof AloftParser.NewExprContext ne) {
            List<String> args = new ArrayList<>();
            if (__.isset(ne.arg_list())) {
                for (AloftParser.Arg_itemContext item : ne.arg_list().arg_item()) {
                    args.add(__.isset(item.expression()) ? emitExprStatic(item.expression(), localCallables, callableClasses) : item.getText());
                }
            }
            return "new " + ne.var_name().getText() + "(" + String.join(", ", args) + ")";
        }
        if (ctx instanceof AloftParser.MultiplicativeExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " " + bin.getChild(1).getText() + " " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.AdditiveExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " " + bin.getChild(1).getText() + " " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.RelationalExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " " + bin.getChild(1).getText() + " " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.EqualityExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " " + bin.getChild(1).getText() + " " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.LogicalAndExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " && " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.LogicalOrExprContext bin) {
            return emitExprStatic(bin.expression(0), localCallables, callableClasses) + " || " + emitExprStatic(bin.expression(1), localCallables, callableClasses);
        }
        if (ctx instanceof AloftParser.TernaryExprContext ter) {
            return "(" + emitExprStatic(ter.expression(0), localCallables, callableClasses) + " ? " + emitExprStatic(ter.expression(1), localCallables, callableClasses) + " : " + emitExprStatic(ter.expression(2), localCallables, callableClasses) + ")";
        }
        return ctx.getText();
    }

    private static String emitPrimaryStatic(AloftParser.PrimaryContext p,
                                            java.util.Map<String, String> localCallables,
                                            Set<String> callableClasses) {
        if (__.isset(p.expression())) return "(" + emitExprStatic(p.expression(), localCallables, callableClasses) + ")";
        if (__.isset(p.literal())) return p.literal().getText();
        if (__.isset(p.html_element())) {
            String id = p.html_element().getText().substring(1);
            return "document.getElementById('" + id + "')";
        }
        if (__.isset(p.array())) return emitArrayStatic(p.array(), localCallables, callableClasses);
        if (__.isset(p.var_name())) return p.var_name().getText();
        return p.getText();
    }

    private static String emitComponentTreeCallStatic(AloftParser.Component_treeContext ct,
                                                      java.util.Map<String, String> localCallables,
                                                      Set<String> callableClasses) {
        String fnName = ct.var_name().getText();
        List<String> args = new ArrayList<>();
        if (__.isset(ct.component_tree_args())) {
            for (AloftParser.Component_tree_argContext arg : ct.component_tree_args().component_tree_arg()) {
                if (__.isset(arg.expression())) {
                    args.add(emitExprStatic(arg.expression(), localCallables, callableClasses));
                } else if (__.isset(arg.html_element())) {
                    String id = arg.html_element().getText().substring(1);
                    args.add("document.getElementById('" + id + "')");
                } else if (__.isset(arg.property())) {
                    args.add(emitPropValueStatic(arg.property().property_value(), localCallables, callableClasses));
                }
            }
        }
        String argList = String.join(", ", args);
        if (localCallables != null && localCallables.containsKey(fnName)) {
            return "(await window.__aloft.call('" + localCallables.get(fnName) + "', '" + fnName + "', [" + argList + "]))";
        }
        return fnName + "(" + argList + ")";
    }

    private String emitArray(AloftParser.ArrayContext arr) {
        return emitArrayStatic(arr, Collections.emptyMap(), Collections.emptySet());
    }

    private static String emitArrayStatic(AloftParser.ArrayContext arr,
                                          java.util.Map<String, String> localCallables,
                                          Set<String> callableClasses) {
        List<String> items = new ArrayList<>();
        for (AloftParser.Property_valueContext pv : arr.property_value()) {
            items.add(emitPropValueStatic(pv, localCallables, callableClasses));
        }
        return "[" + String.join(", ", items) + "]";
    }

    private String emitObjectLiteral(AloftParser.Object_literalContext obj) {
        return emitObjectLiteralStatic(obj, Collections.emptyMap(), Collections.emptySet());
    }

    private static String emitObjectLiteralStatic(AloftParser.Object_literalContext obj,
                                                  java.util.Map<String, String> localCallables,
                                                  Set<String> callableClasses) {
        List<String> entries = new ArrayList<>();
        for (AloftParser.Object_entryContext e : obj.object_entry()) {
            String k = __.isset(e.property_name()) ? e.property_name().getText() : e.string().getText();
            entries.add(k + ": " + emitPropValueStatic(e.property_value(), localCallables, callableClasses));
        }
        return "{ " + String.join(", ", entries) + " }";
    }

    private static String emitPropValueStatic(AloftParser.Property_valueContext pv,
                                              java.util.Map<String, String> localCallables,
                                              Set<String> callableClasses) {
        if (__.isset(pv.expression())) return emitExprStatic(pv.expression(), localCallables, callableClasses);
        if (__.isset(pv.array())) return emitArrayStatic(pv.array(), localCallables, callableClasses);
        if (__.isset(pv.object_literal())) return emitObjectLiteralStatic(pv.object_literal(), localCallables, callableClasses);
        return pv.getText();
    }

    @Override
    public ArrayList<String> imports() { return null; }

    @Override
    public String extendsClassName() { return parentClassName; }

    @Override
    public String[] constructorArgs() { return new String[0]; }

    public static String getMethod() { return "class_decl"; }
    public static Class<?> getContextClass() { return AloftParser.Class_declContext.class; }
    public static Class<?> getObjectClass() { return null; }
}
