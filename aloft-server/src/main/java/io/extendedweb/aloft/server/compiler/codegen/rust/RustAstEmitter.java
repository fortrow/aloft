package io.extendedweb.aloft.server.compiler.codegen.rust;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Transpiles Aloft universal {@code class} declarations and front-end/back-end {@code update}
 * function ASTs into memory-safe ({@code #![forbid(unsafe_code)]}) Rust source code
 * targeting {@code aloft_runtime}.
 */
public final class RustAstEmitter {

    public enum Mode {
        UNIVERSAL_CLASS,
        FRONTEND_UPDATE
    }

    /**
     * Built-in {@code @extendedweb/*} module class names mapped to their {@code AloftCapabilityRegistry} IDs.
     * Enables direct `.aloft` calls such as {@code Camera.capture(...)}, {@code Intl.t(...)},
     * {@code Bitwise.setBit(...)}, or {@code SecureStorage.get(...)} to compile natively into Rust
     * {@code ctx.capabilities.invoke(capId, action, params)} calls.
     */
    public static final Map<String, String> BUILTIN_MODULE_CAPABILITIES = Map.ofEntries(
            Map.entry("WebSockets", "websockets"),
            Map.entry("Camera", "camera"),
            Map.entry("Bluetooth", "bluetooth"),
            Map.entry("AppLinks", "applinks"),
            Map.entry("Geolocation", "geolocation"),
            Map.entry("Biometrics", "biometrics"),
            Map.entry("Notifications", "notifications"),
            Map.entry("Clipboard", "clipboard"),
            Map.entry("Share", "share"),
            Map.entry("DevTools", "devtools"),
            Map.entry("Offline", "offline"),
            Map.entry("Device", "lifecycle"),
            Map.entry("Lifecycle", "lifecycle"),
            Map.entry("FileSystem", "filesystem"),
            Map.entry("SecureStorage", "secure-storage"),
            Map.entry("OAuth", "oauth"),
            Map.entry("JFluxCrypto", "encrypted-api"),
            Map.entry("EncryptedApi", "encrypted-api"),
            Map.entry("Intl", "intl"),
            Map.entry("Encoding", "encoding"),
            Map.entry("Crypto", "crypto"),
            Map.entry("Uuid", "uuid"),
            Map.entry("Pdf", "pdf"),
            Map.entry("Xml", "xml"),
            Map.entry("Bitwise", "bitwise"),
            Map.entry("Csv", "csv"),
            Map.entry("Shell", "shell")
    );

    private RustAstEmitter() { }

    public static String emitUniversalClass(ClassAloftObject clazz) {
        if (clazz == null || !(clazz.getContext() instanceof AloftParser.Class_declContext classCtx)) {
            return "";
        }
        String name = clazz.getName();
        StringBuilder sb = new StringBuilder();
        sb.append("#![allow(dead_code, unused_variables, unused_mut, non_snake_case)]\n\n");
        sb.append("use aloft_runtime::{AloftRt, AloftVal};\n");
        sb.append("use serde_json::{json, Value};\n\n");

        List<AloftParser.SyntaxContext> body = classCtx.curly_block().syntax();
        Set<String> declaredFields = new LinkedHashSet<>();
        Map<String, String> fieldInits = new LinkedHashMap<>();

        for (AloftParser.SyntaxContext stmt : body) {
            if (!__.isset(stmt.declare_variable())) continue;
            AloftParser.Declare_variableContext decl = stmt.declare_variable();
            if (__.isset(decl.query())) continue;
            AloftParser.VariableContext varCtx = decl.variable();
            if (!__.isset(varCtx)) continue;
            boolean isPrivate = __.isset(varCtx.private_named_multiple());
            AloftParser.Var_namesContext namesCtx = isPrivate ? varCtx.private_named_multiple().var_names() : varCtx.var_names();
            if (!__.isset(namesCtx)) continue;

            String init = emitDeclInit(decl, Mode.UNIVERSAL_CLASS, Collections.emptySet(), declaredFields, Collections.emptyMap());
            for (AloftParser.Var_nameContext vn : namesCtx.var_name()) {
                String fn = vn.getText();
                declaredFields.add(fn);
                fieldInits.put(fn, init);
            }
        }

        sb.append("#[derive(Debug, Clone, Default)]\n");
        sb.append("pub struct ").append(name).append(" {\n");
        for (String f : declaredFields) {
            sb.append("    pub ").append(f).append(": AloftVal,\n");
        }
        sb.append("}\n\n");

        sb.append("impl ").append(name).append(" {\n");

        // Constructor
        boolean hasCtor = false;
        for (AloftParser.SyntaxContext stmt : body) {
            if (!__.isset(stmt.constructor())) continue;
            hasCtor = true;
            AloftParser.ConstructorContext ctor = stmt.constructor();
            List<String> params = extractParamNames(ctor.var_args());
            sb.append("    pub fn new(").append(formatRustParams(params)).append(") -> Self {\n");
            sb.append("        let mut me = Self {\n");
            for (Map.Entry<String, String> e : fieldInits.entrySet()) {
                sb.append("            ").append(e.getKey()).append(": ").append(e.getValue()).append(",\n");
            }
            sb.append("        };\n");
            Set<String> scope = new LinkedHashSet<>(params);
            emitBlock(ctor.function_curly_block(), sb, "        ", Mode.UNIVERSAL_CLASS, scope, declaredFields, new LinkedHashMap<>(), false, true);
            sb.append("        me\n");
            sb.append("    }\n\n");
        }
        if (!hasCtor) {
            sb.append("    pub fn new() -> Self {\n");
            sb.append("        Self {\n");
            for (Map.Entry<String, String> e : fieldInits.entrySet()) {
                sb.append("            ").append(e.getKey()).append(": ").append(e.getValue()).append(",\n");
            }
            sb.append("        }\n");
            sb.append("    }\n\n");
        }

        // Methods
        for (AloftParser.SyntaxContext stmt : body) {
            if (!__.isset(stmt.function())) continue;
            AloftParser.FunctionContext fn = stmt.function();
            AloftParser.Function_declarationContext decl = fn.function_declaration();
            if (!__.isset(decl)) continue;
            boolean isStatic = __.isset(decl.STATIC_ACCESS());
            boolean isCallable = __.isset(decl.function_types()) && __.isset(decl.function_types().callable_return_type());
            if (isCallable) continue;

            String methodName = __.isset(decl.name_declaration().private_named())
                    ? decl.name_declaration().private_named().var_name().getText()
                    : decl.name_declaration().var_name().getText();
            List<String> params = extractParamNames(decl.var_args());
            String selfParam = isStatic ? "" : (params.isEmpty() ? "&self" : "&self, ");
            sb.append("    pub fn ").append(methodName).append("(").append(selfParam).append(formatRustParams(params)).append(") -> AloftVal {\n");
            Set<String> scope = new LinkedHashSet<>(params);
            boolean hasReturn = emitBlock(fn.function_curly_block(), sb, "        ", Mode.UNIVERSAL_CLASS, scope, declaredFields, new LinkedHashMap<>(), false, false);
            if (!hasReturn) {
                sb.append("        Value::Null\n");
            }
            sb.append("    }\n\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    public static String emitFrontendUpdateFn(AloftFunctionContainer fn, Set<String> stateVars) {
        StringBuilder sb = new StringBuilder();
        List<String> params = fn.getArgs() != null ? fn.getArgs() : Collections.emptyList();
        String extraParams = params.isEmpty() ? "" : ", " + formatRustParams(params);
        sb.append("pub fn ").append(fn.getName()).append("(ctx: &AloftSceneContext").append(extraParams).append(") {\n");
        Set<String> scope = new LinkedHashSet<>(params);
        emitBlock(fn.getBody(), sb, "    ", Mode.FRONTEND_UPDATE, scope, stateVars, new LinkedHashMap<>(), true, false);
        sb.append("}\n");
        return sb.toString();
    }

    public static String emitBackendUpdateStub(String componentName, AloftFunctionContainer fn) {
        StringBuilder sb = new StringBuilder();
        List<String> params = fn.getArgs() != null ? fn.getArgs() : Collections.emptyList();
        String extraParams = params.isEmpty() ? "" : ", " + formatRustParams(params);
        sb.append("pub fn ").append(fn.getName()).append("(ctx: &AloftSceneContext").append(extraParams).append(") {\n");
        sb.append("    let args: Vec<AloftVal> = vec![").append(String.join(", ", params)).append("];\n");
        sb.append("    let _ = ctx.rpc.invoke_backend_update(").append(quote(componentName))
                .append(", ").append(quote(fn.getName())).append(", args, &ctx.dom, &ctx.state);\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static boolean emitBlock(
            AloftParser.Function_curly_blockContext block,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean isVoid,
            boolean inCtor
    ) {
        if (!__.isset(block)) return false;
        boolean endedWithReturn = false;
        for (AloftParser.Function_syntaxContext fs : block.function_syntax()) {
            endedWithReturn = false;
            if (__.isset(fs.return_statement())) {
                AloftParser.Return_statementContext ret = fs.return_statement();
                if (isVoid) {
                    sb.append(indent).append("return;\n");
                } else if (__.isset(ret.expression())) {
                    sb.append(indent).append("return ").append(emitExpr(ret.expression(), mode, locals, memberFields, classVarTypes, inCtor)).append(";\n");
                } else if (__.isset(ret.object_literal())) {
                    sb.append(indent).append("return ").append(emitObjectLiteral(ret.object_literal(), mode, locals, memberFields, classVarTypes, inCtor)).append(";\n");
                } else if (__.isset(ret.array())) {
                    sb.append(indent).append("return ").append(emitArray(ret.array(), mode, locals, memberFields, classVarTypes, inCtor)).append(";\n");
                } else {
                    sb.append(indent).append("return Value::Null;\n");
                }
                endedWithReturn = true;
            } else if (__.isset(fs.declare_variable())) {
                AloftParser.Declare_variableContext dv = fs.declare_variable();
                if (__.isset(dv.query())) continue;
                AloftParser.Var_namesContext names = __.isset(dv.variable().private_named_multiple())
                        ? dv.variable().private_named_multiple().var_names()
                        : dv.variable().var_names();
                String newCls = detectNewClass(dv.expression());
                String val = emitDeclInit(dv, mode, locals, memberFields, classVarTypes);
                for (AloftParser.Var_nameContext vn : names.var_name()) {
                    String varName = vn.getText();
                    if (newCls != null) classVarTypes.put(varName, newCls);
                    if (locals.add(varName)) {
                        sb.append(indent).append("let mut ").append(varName).append(" = ").append(val).append(";\n");
                    } else {
                        sb.append(indent).append(varName).append(" = ").append(val).append(";\n");
                    }
                }
            } else if (__.isset(fs.assign_variable())) {
                emitAssignment(fs.assign_variable(), sb, indent, mode, locals, memberFields, classVarTypes, inCtor);
            } else if (__.isset(fs.if_statement())) {
                emitIf(fs.if_statement(), sb, indent, mode, locals, memberFields, classVarTypes, isVoid, inCtor);
            } else if (__.isset(fs.loop_statement())) {
                emitLoop(fs.loop_statement(), sb, indent, mode, locals, memberFields, classVarTypes, isVoid, inCtor);
            } else if (__.isset(fs.break_statement())) {
                sb.append(indent).append("break;\n");
            } else if (__.isset(fs.continue_statement())) {
                sb.append(indent).append("continue;\n");
            } else if (__.isset(fs.goto_statement())) {
                AloftParser.Goto_statementContext gt = fs.goto_statement();
                String target = __.isset(gt.expression())
                        ? "AloftRt::to_string(&" + emitExpr(gt.expression(), mode, locals, memberFields, classVarTypes, inCtor) + ")"
                        : quote(gt.getChild(1).getText()) + ".to_string()";
                if (mode == Mode.FRONTEND_UPDATE) {
                    sb.append(indent).append("ctx.navigate(&").append(target).append(");\n");
                }
            } else if (__.isset(fs.expression_statement())) {
                sb.append(indent).append("let _ = ").append(emitExpr(fs.expression_statement().expression(), mode, locals, memberFields, classVarTypes, inCtor)).append(";\n");
            }
        }
        return endedWithReturn;
    }

    private static void emitAssignment(
            AloftParser.Assign_variableContext av,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        if (__.isset(av.query())) return;
        String rawLhs = av.assignable().getText().replace("->", ".");
        String op = av.assign_op().getText();
        String newCls = detectNewClass(av.expression());
        String rhs = __.isset(av.expression()) ? emitExpr(av.expression(), mode, locals, memberFields, classVarTypes, inCtor)
                : (__.isset(av.object_literal()) ? emitObjectLiteral(av.object_literal(), mode, locals, memberFields, classVarTypes, inCtor)
                : (__.isset(av.array()) ? emitArray(av.array(), mode, locals, memberFields, classVarTypes, inCtor) : "Value::Null"));

        if (rawLhs.startsWith("#")) {
            int dot = rawLhs.indexOf('.');
            if (dot > 1) {
                String id = rawLhs.substring(1, dot);
                String prop = rawLhs.substring(dot + 1);
                String valExpr = "let __v = " + rhs + "; ";
                switch (prop) {
                    case "value" -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().set_value(AloftRt::to_string(&__v)); ctx.dom.mark_dirty(); }\n");
                    case "textContent", "innerText" -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().text_content = AloftRt::to_string(&__v); ctx.dom.mark_dirty(); }\n");
                    case "className" -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().set_class_name(AloftRt::to_string(&__v)); ctx.dom.mark_dirty(); }\n");
                    case "hidden" -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().hidden = AloftRt::truthy(&__v); ctx.dom.mark_dirty(); }\n");
                    case "disabled" -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().disabled = AloftRt::truthy(&__v); ctx.dom.mark_dirty(); }\n");
                    default -> sb.append(indent).append("{ ").append(valExpr)
                            .append("ctx.dom.get(").append(quote(id)).append(").borrow_mut().attributes.insert(")
                            .append(quote(prop)).append(".into(), AloftRt::to_string(&__v)); ctx.dom.mark_dirty(); }\n");
                }
            }
            return;
        }
        if (rawLhs.contains(".")) {
            int lastDot = rawLhs.lastIndexOf('.');
            String target = rawLhs.substring(0, lastDot);
            String prop = rawLhs.substring(lastDot + 1);
            if ("this".equals(target) && mode == Mode.FRONTEND_UPDATE) {
                sb.append(indent).append("ctx.state.set(").append(quote(prop)).append(", ").append(rhs).append(");\n");
            } else if ("this".equals(target) && mode == Mode.UNIVERSAL_CLASS && memberFields.contains(prop)) {
                String recv = inCtor ? "me" : "self";
                sb.append(indent).append(recv).append(".").append(prop).append(" = ").append(rhs).append(";\n");
            }
            return;
        }
        if (mode == Mode.FRONTEND_UPDATE && memberFields.contains(rawLhs) && !locals.contains(rawLhs)) {
            sb.append(indent).append("ctx.state.set(").append(quote(rawLhs)).append(", ").append(rhs).append(");\n");
            return;
        }
        if (newCls != null) classVarTypes.put(rawLhs, newCls);
        if ("+=".equals(op)) {
            sb.append(indent).append(rawLhs).append(" = AloftRt::add(&").append(rawLhs).append(", &(").append(rhs).append("));\n");
        } else if (locals.contains(rawLhs)) {
            sb.append(indent).append(rawLhs).append(" = ").append(rhs).append(";\n");
        } else {
            locals.add(rawLhs);
            sb.append(indent).append("let mut ").append(rawLhs).append(" = ").append(rhs).append(";\n");
        }
    }

    private static void emitIf(
            AloftParser.If_statementContext ctx,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean isVoid,
            boolean inCtor
    ) {
        List<AloftParser.Condition_exprContext> conds = ctx.condition_expr();
        List<AloftParser.Function_curly_blockContext> blocks = ctx.function_curly_block();
        sb.append(indent).append("if AloftRt::truthy(&(").append(emitExpr(conds.get(0).expression(), mode, locals, memberFields, classVarTypes, inCtor)).append(")) {\n");
        emitBlock(blocks.get(0), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, new LinkedHashMap<>(classVarTypes), isVoid, inCtor);
        for (int i = 1; i < conds.size(); i++) {
            sb.append(indent).append("} else if AloftRt::truthy(&(").append(emitExpr(conds.get(i).expression(), mode, locals, memberFields, classVarTypes, inCtor)).append(")) {\n");
            emitBlock(blocks.get(i), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, new LinkedHashMap<>(classVarTypes), isVoid, inCtor);
        }
        if (blocks.size() > conds.size()) {
            sb.append(indent).append("} else {\n");
            emitBlock(blocks.get(blocks.size() - 1), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, new LinkedHashMap<>(classVarTypes), isVoid, inCtor);
        }
        sb.append(indent).append("}\n");
    }

    private static void emitLoop(
            AloftParser.Loop_statementContext ctx,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean isVoid,
            boolean inCtor
    ) {
        if (__.isset(ctx.WHILE_KEYWORD()) || __.isset(ctx.UNTIL_KEYWORD())) {
            sb.append(indent).append("while AloftRt::truthy(&(")
                    .append(emitExpr(ctx.condition_expr().expression(), mode, locals, memberFields, classVarTypes, inCtor)).append(")) {\n");
            emitBlock(ctx.function_curly_block(), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, new LinkedHashMap<>(classVarTypes), isVoid, inCtor);
            sb.append(indent).append("}\n");
        }
    }

    private static String emitExpr(
            AloftParser.ExpressionContext ctx,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        if (!__.isset(ctx)) return "Value::Null";
        if (ctx instanceof AloftParser.PrimaryExprContext p) {
            return emitPrimary(p.primary(), mode, locals, memberFields, classVarTypes, inCtor);
        }
        if (ctx instanceof AloftParser.UnaryExprContext u) {
            String op = u.getChild(0).getText();
            String inner = emitExpr(u.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            if ("!".equals(op)) return "json!(!AloftRt::truthy(&(" + inner + ")))";
            if ("-".equals(op)) return "json!(-AloftRt::num(&(" + inner + ")))";
            return inner;
        }
        if (ctx instanceof AloftParser.NewExprContext n) {
            String cls = n.var_name().getText();
            List<String> args = emitArgs(n.arg_list(), mode, locals, memberFields, classVarTypes, inCtor);
            return "crate::classes::" + cls + "::new(" + String.join(", ", args) + ")";
        }
        if (ctx instanceof AloftParser.MemberExprContext m) {
            // Special-case #id.value / #id.textContent / #id.className
            if (m.expression() instanceof AloftParser.PrimaryExprContext pe && __.isset(pe.primary().html_element())) {
                String raw = pe.primary().html_element().getText();
                String id = raw.startsWith("#") ? raw.substring(1) : raw;
                String prop = m.var_name().getText();
                return switch (prop) {
                    case "value" -> "json!(ctx.dom.get(" + quote(id) + ").borrow().value().to_string())";
                    case "textContent", "innerText" -> "json!(ctx.dom.get(" + quote(id) + ").borrow().text_content.clone())";
                    case "className" -> "json!(ctx.dom.get(" + quote(id) + ").borrow().class_name.clone())";
                    case "hidden" -> "json!(ctx.dom.get(" + quote(id) + ").borrow().hidden)";
                    case "disabled" -> "json!(ctx.dom.get(" + quote(id) + ").borrow().disabled)";
                    default -> "Value::Null";
                };
            }
            // Math constants (Math.PI, Math.E, Math.TAU)
            if (m.expression() instanceof AloftParser.PrimaryExprContext pe
                    && __.isset(pe.primary().var_name())
                    && "Math".equals(pe.primary().var_name().getText())
                    && !locals.contains("Math") && !memberFields.contains("Math")) {
                return switch (m.var_name().getText()) {
                    case "PI" -> "json!(AloftRt::PI)";
                    case "E" -> "json!(AloftRt::E)";
                    case "TAU" -> "json!(AloftRt::TAU)";
                    default -> "Value::Null";
                };
            }
            String target = emitExpr(m.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            String prop = m.var_name().getText();
            if ("self".equals(target) && mode == Mode.FRONTEND_UPDATE) {
                return "ctx.state.get(" + quote(prop) + ")";
            }
            if (("self".equals(target) || "me".equals(target)) && mode == Mode.UNIVERSAL_CLASS && memberFields.contains(prop)) {
                return target + "." + prop + ".clone()";
            }
            return "AloftRt::prop(&(" + target + "), " + quote(prop) + ")";
        }
        if (ctx instanceof AloftParser.CallExprContext c) {
            List<String> args = emitArgs(c.arg_list(), mode, locals, memberFields, classVarTypes, inCtor);
            if (c.expression() instanceof AloftParser.MemberExprContext m) {
                String method = m.var_name().getText();
                if (m.expression() instanceof AloftParser.PrimaryExprContext pe
                        && __.isset(pe.primary().var_name())) {
                    String rawTarget = pe.primary().var_name().getText();
                    // Native Math.* compilation
                    if ("Math".equals(rawTarget) && !locals.contains("Math") && !memberFields.contains("Math")) {
                        String mathRs = emitRustMathCall(method, args);
                        if (mathRs != null) return mathRs;
                    }
                    // Compile built-in @extendedweb/* module static calls directly to AloftCapabilityRegistry::invoke
                    String capId = BUILTIN_MODULE_CAPABILITIES.get(rawTarget);
                    if (capId != null && !locals.contains(rawTarget) && !memberFields.contains(rawTarget)
                            && !classVarTypes.containsKey(rawTarget)) {
                        return emitCapabilityCall(capId, method, c.arg_list(), args, mode);
                    }
                }
                String obj = emitExpr(m.expression(), mode, locals, memberFields, classVarTypes, inCtor);
                return emitMethodCall(obj, method, args, classVarTypes);
            }
            if (c.expression() instanceof AloftParser.PrimaryExprContext pe && __.isset(pe.primary().var_name())) {
                String fnName = pe.primary().var_name().getText();
                String nativeRs = emitRustNativeCall(fnName, args, mode);
                if (nativeRs != null) return nativeRs;
            }
            String callee = emitExpr(c.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            return callee + "(" + String.join(", ", args) + ")";
        }
        if (ctx instanceof AloftParser.AdditiveExprContext a) {
            String l = emitExpr(a.expression(0), mode, locals, memberFields, classVarTypes, inCtor);
            String r = emitExpr(a.expression(1), mode, locals, memberFields, classVarTypes, inCtor);
            return "+".equals(a.getChild(1).getText())
                    ? "AloftRt::add(&(" + l + "), &(" + r + "))"
                    : "AloftRt::sub(&(" + l + "), &(" + r + "))";
        }
        if (ctx instanceof AloftParser.MultiplicativeExprContext m) {
            String l = emitExpr(m.expression(0), mode, locals, memberFields, classVarTypes, inCtor);
            String r = emitExpr(m.expression(1), mode, locals, memberFields, classVarTypes, inCtor);
            return switch (m.getChild(1).getText()) {
                case "*" -> "AloftRt::mul(&(" + l + "), &(" + r + "))";
                case "/" -> "AloftRt::div(&(" + l + "), &(" + r + "))";
                default -> "AloftRt::rem(&(" + l + "), &(" + r + "))";
            };
        }
        if (ctx instanceof AloftParser.EqualityExprContext e) {
            String l = emitExpr(e.expression(0), mode, locals, memberFields, classVarTypes, inCtor);
            String r = emitExpr(e.expression(1), mode, locals, memberFields, classVarTypes, inCtor);
            String op = e.getChild(1).getText();
            return op.startsWith("!")
                    ? "json!(AloftRt::neq(&(" + l + "), &(" + r + ")))"
                    : "json!(AloftRt::eq(&(" + l + "), &(" + r + ")))";
        }
        if (ctx instanceof AloftParser.RelationalExprContext r) {
            String l = emitExpr(r.expression(0), mode, locals, memberFields, classVarTypes, inCtor);
            String ri = emitExpr(r.expression(1), mode, locals, memberFields, classVarTypes, inCtor);
            return switch (r.getChild(1).getText()) {
                case "<" -> "json!(AloftRt::lt(&(" + l + "), &(" + ri + ")))";
                case "<=" -> "json!(AloftRt::lte(&(" + l + "), &(" + ri + ")))";
                case ">" -> "json!(AloftRt::gt(&(" + l + "), &(" + ri + ")))";
                default -> "json!(AloftRt::gte(&(" + l + "), &(" + ri + ")))";
            };
        }
        if (ctx instanceof AloftParser.LogicalAndExprContext a) {
            return "json!(AloftRt::truthy(&(" + emitExpr(a.expression(0), mode, locals, memberFields, classVarTypes, inCtor)
                    + ")) && AloftRt::truthy(&(" + emitExpr(a.expression(1), mode, locals, memberFields, classVarTypes, inCtor) + ")))";
        }
        if (ctx instanceof AloftParser.LogicalOrExprContext o) {
            return "json!(AloftRt::truthy(&(" + emitExpr(o.expression(0), mode, locals, memberFields, classVarTypes, inCtor)
                    + ")) || AloftRt::truthy(&(" + emitExpr(o.expression(1), mode, locals, memberFields, classVarTypes, inCtor) + ")))";
        }
        if (ctx instanceof AloftParser.IssetCallExprContext isc) {
            String target = emitExpr(isc.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            boolean neg = __.isset(isc.NOT());
            if (__.isset(isc.ISSET_KEYWORD())) {
                return neg ? "json!((" + target + ").is_null())" : "json!(!(" + target + ").is_null())";
            }
            return neg ? "json!(AloftRt::len(&(" + target + ")) > 0)" : "json!(AloftRt::len(&(" + target + ")) == 0)";
        }
        if (ctx instanceof AloftParser.PostfixIssetExprContext pis) {
            String target = emitExpr(pis.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            boolean neg = __.isset(pis.NOT());
            if (__.isset(pis.ISSET_KEYWORD())) {
                return neg ? "json!((" + target + ").is_null())" : "json!(!(" + target + ").is_null())";
            }
            return neg ? "json!(AloftRt::len(&(" + target + ")) > 0)" : "json!(AloftRt::len(&(" + target + ")) == 0)";
        }
        if (ctx instanceof AloftParser.TernaryExprContext t) {
            return "(if AloftRt::truthy(&(" + emitExpr(t.expression(0), mode, locals, memberFields, classVarTypes, inCtor) + ")) { "
                    + emitExpr(t.expression(1), mode, locals, memberFields, classVarTypes, inCtor) + " } else { "
                    + emitExpr(t.expression(2), mode, locals, memberFields, classVarTypes, inCtor) + " })";
        }
        return "Value::Null";
    }

    private static String emitRustMathCall(String fn, List<String> args) {
        String a0 = args.size() > 0 ? args.get(0) : "json!(0)";
        String a1 = args.size() > 1 ? args.get(1) : "json!(0)";
        String a2 = args.size() > 2 ? args.get(2) : "json!(0)";
        return switch (fn) {
            case "abs" -> "AloftRt::math_abs(&(" + a0 + "))";
            case "floor" -> "AloftRt::math_floor(&(" + a0 + "))";
            case "ceil" -> "AloftRt::math_ceil(&(" + a0 + "))";
            case "round" -> "AloftRt::math_round(&(" + a0 + "))";
            case "trunc" -> "AloftRt::math_trunc(&(" + a0 + "))";
            case "sign" -> "AloftRt::math_sign(&(" + a0 + "))";
            case "min" -> "AloftRt::math_min(&(" + a0 + "), &(" + a1 + "))";
            case "max" -> "AloftRt::math_max(&(" + a0 + "), &(" + a1 + "))";
            case "clamp" -> "AloftRt::math_clamp(&(" + a0 + "), &(" + a1 + "), &(" + a2 + "))";
            case "pow" -> "AloftRt::math_pow(&(" + a0 + "), &(" + a1 + "))";
            case "sqrt" -> "AloftRt::math_sqrt(&(" + a0 + "))";
            case "cbrt" -> "AloftRt::math_cbrt(&(" + a0 + "))";
            case "hypot" -> "AloftRt::math_hypot(&(" + a0 + "), &(" + a1 + "))";
            case "sin" -> "AloftRt::math_sin(&(" + a0 + "))";
            case "cos" -> "AloftRt::math_cos(&(" + a0 + "))";
            case "tan" -> "AloftRt::math_tan(&(" + a0 + "))";
            case "asin" -> "AloftRt::math_asin(&(" + a0 + "))";
            case "acos" -> "AloftRt::math_acos(&(" + a0 + "))";
            case "atan" -> "AloftRt::math_atan(&(" + a0 + "))";
            case "atan2" -> "AloftRt::math_atan2(&(" + a0 + "), &(" + a1 + "))";
            case "log" -> "AloftRt::math_log(&(" + a0 + "))";
            case "log10" -> "AloftRt::math_log10(&(" + a0 + "))";
            case "log2" -> "AloftRt::math_log2(&(" + a0 + "))";
            case "exp" -> "AloftRt::math_exp(&(" + a0 + "))";
            case "random" -> "AloftRt::math_random()";
            case "randomInt" -> "AloftRt::math_random_int(&(" + a0 + "), &(" + a1 + "))";
            case "lerp" -> "AloftRt::math_lerp(&(" + a0 + "), &(" + a1 + "), &(" + a2 + "))";
            case "toRadians" -> "AloftRt::math_to_radians(&(" + a0 + "))";
            case "toDegrees" -> "AloftRt::math_to_degrees(&(" + a0 + "))";
            default -> null;
        };
    }

    private static String emitRustNativeCall(String fn, List<String> args, Mode mode) {
        String a0 = args.size() > 0 ? args.get(0) : "Value::Null";
        String a1 = args.size() > 1 ? args.get(1) : "Value::Null";
        String a2 = args.size() > 2 ? args.get(2) : "Value::Null";
        if (mode == Mode.FRONTEND_UPDATE) {
            switch (fn) {
                case "mount":
                    if (args.size() == 1) return "{ ctx.mount(\"#aloft-app\", &AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                    if (args.size() >= 2) return "{ ctx.mount(&AloftRt::to_string(&(" + a0 + ")), &AloftRt::to_string(&(" + a1 + "))); Value::Null }";
                    break;
                case "unmount":
                    return "{ ctx.unmount(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "setSlot":
                    return "{ ctx.set_slot(&AloftRt::to_string(&(" + a0 + ")), &AloftRt::to_string(&(" + a1 + "))); Value::Null }";
                case "clearSlot":
                    return "{ ctx.clear_slot(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "show":
                    return "{ ctx.show(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "hide":
                    return "{ ctx.hide(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "toggle":
                    return "{ ctx.toggle(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "setTitle":
                    return "{ ctx.set_title(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                case "toast":
                    return "{ ctx.toast(\"\", &AloftRt::to_string(&(" + a0 + ")), " + (args.size() > 1 ? "&AloftRt::to_string(&(" + a1 + "))" : "\"info\"") + "); Value::Null }";
                case "notify":
                    return "{ ctx.toast(&AloftRt::to_string(&(" + a0 + ")), &AloftRt::to_string(&(" + a1 + ")), " + (args.size() > 2 ? "&AloftRt::to_string(&(" + a2 + "))" : "\"info\"") + "); Value::Null }";
                case "setState":
                    return "{ ctx.state.set(&AloftRt::to_string(&(" + a0 + ")), " + a1 + "); Value::Null }";
                case "getState":
                    return "ctx.state.get(&AloftRt::to_string(&(" + a0 + ")))";
                case "navigate", "redirect":
                    return "{ ctx.navigate(&AloftRt::to_string(&(" + a0 + "))); Value::Null }";
                default:
                    break;
            }
        }
        return switch (fn) {
            case "len" -> "json!(AloftRt::len(&(" + a0 + ")))";
            case "str" -> "Value::String(AloftRt::to_string(&(" + a0 + ")))";
            case "trim" -> "AloftRt::trim(&(" + a0 + "))";
            case "lower" -> "AloftRt::lower(&(" + a0 + "))";
            case "upper" -> "AloftRt::upper(&(" + a0 + "))";
            case "replace" -> "AloftRt::replace(&(" + a0 + "), &(" + a1 + "), &(" + a2 + "))";
            case "split" -> "AloftRt::split(&(" + a0 + "), &(" + a1 + "))";
            case "join" -> "AloftRt::join(&(" + a0 + "), &(" + a1 + "))";
            case "startsWith" -> "AloftRt::starts_with(&(" + a0 + "), &(" + a1 + "))";
            case "endsWith" -> "AloftRt::ends_with(&(" + a0 + "), &(" + a1 + "))";
            case "contains" -> "json!(AloftRt::contains(&(" + a0 + "), &(" + a1 + ")))";
            case "substr" -> args.size() >= 3
                    ? "AloftRt::substr(&(" + a0 + "), &(" + a1 + "), Some(&(" + a2 + ")))"
                    : "AloftRt::substr(&(" + a0 + "), &(" + a1 + "), None)";
            case "indexOf" -> "AloftRt::index_of(&(" + a0 + "), &(" + a1 + "))";
            case "parseInt" -> "AloftRt::parse_int(&(" + a0 + "))";
            case "parseFloat" -> "AloftRt::parse_float(&(" + a0 + "))";
            case "toFixed" -> "AloftRt::to_fixed(&(" + a0 + "), &(" + a1 + "))";
            case "push" -> "AloftRt::push(&(" + a0 + "), " + a1 + ")";
            case "pop" -> "AloftRt::pop(&(" + a0 + "))";
            case "slice" -> args.size() >= 3
                    ? "AloftRt::slice(&(" + a0 + "), &(" + a1 + "), Some(&(" + a2 + ")))"
                    : "AloftRt::slice(&(" + a0 + "), &(" + a1 + "), None)";
            case "keys" -> "AloftRt::keys(&(" + a0 + "))";
            case "values" -> "AloftRt::values(&(" + a0 + "))";
            case "merge" -> "AloftRt::merge(&(" + a0 + "), &(" + a1 + "))";
            case "range" -> "AloftRt::range(&(" + a0 + "), &(" + a1 + "))";
            case "reverse" -> "AloftRt::reverse(&(" + a0 + "))";
            case "sort" -> "AloftRt::sort(&(" + a0 + "))";
            case "jsonEncode" -> "AloftRt::json_encode(&(" + a0 + "))";
            case "jsonDecode" -> "AloftRt::json_decode(&(" + a0 + "))";
            case "now" -> "AloftRt::now()";
            case "isoNow" -> "AloftRt::iso_now()";
            case "log", "print" -> "AloftRt::log(&(" + a0 + "))";
            default -> null;
        };
    }

    private static String emitCapabilityCall(
            String capId,
            String action,
            AloftParser.Arg_listContext rawArgList,
            List<String> emittedArgs,
            Mode mode
    ) {
        String paramsExpr;
        if (emittedArgs.isEmpty()) {
            paramsExpr = "json!({})";
        } else if (emittedArgs.size() == 1
                && __.isset(rawArgList)
                && rawArgList.arg_item().size() == 1
                && __.isset(rawArgList.arg_item(0).object_literal())) {
            paramsExpr = emittedArgs.get(0);
        } else {
            List<String> entries = new ArrayList<>();
            List<String> namedKeys = capabilityPositionalParamNames(capId, action);
            for (int i = 0; i < emittedArgs.size() && i < namedKeys.size(); i++) {
                entries.add("(" + quote(namedKeys.get(i)) + ", " + emittedArgs.get(i) + ")");
            }
            entries.add("(\"args\", Value::Array(vec![" + String.join(", ", emittedArgs) + "]))");
            paramsExpr = "AloftRt::obj(vec![" + String.join(", ", entries) + "])";
        }
        String receiver = (mode == Mode.FRONTEND_UPDATE)
                ? "ctx.capabilities"
                : "aloft_runtime::AloftCapabilityRegistry::with_builtins()";
        return receiver + ".invoke(" + quote(capId) + ", " + quote(action) + ", " + paramsExpr + ").unwrap_or(Value::Null)";
    }

    private static List<String> capabilityPositionalParamNames(String capId, String action) {
        return switch (action) {
            case "openUrl", "parseUrl", "canOpenUrl" -> List.of("url");
            case "buildLink" -> List.of("domain", "path");
            case "writeText" -> List.of("text");
            case "get", "remove", "delete", "exists", "readText", "listDir", "mkdir" -> List.of("key", "path");
            case "set", "writeFile", "writeTextFile" -> List.of("key", "value");
            case "haptic" -> List.of("style");
            case "t", "translate" -> List.of("key", "params");
            case "setLocale", "isRtl", "direction", "wrapBidi" -> List.of("locale", "text");
            case "setBit", "clearBit", "toggleBit", "testBit" -> List.of("value", "bit");
            case "and", "or", "xor", "shl", "shr", "ushr", "hasFlag", "setFlag", "clearFlag" -> List.of("a", "b");
            case "not", "popcount", "clz32", "ctz32", "toBinary", "toHex" -> List.of("value");
            case "base64Encode", "base64Decode", "base64UrlEncode", "base64UrlDecode",
                 "base58Encode", "base58Decode", "hexEncode", "hexDecode",
                 "urlEncode", "urlDecode", "htmlEscape", "htmlUnescape",
                 "sha256", "sha512", "sha3_256", "parse", "stringify", "format" -> List.of("value", "options");
            case "exec", "run" -> List.of("command", "args");
            case "show" -> List.of("title", "body");
            case "authenticate" -> List.of("reason");
            case "capture", "scan", "connect", "getCurrentPosition" -> List.of("options");
            default -> List.of("arg0", "arg1", "arg2", "arg3");
        };
    }

    private static String emitMethodCall(String obj, String method, List<String> args, Map<String, String> classVarTypes) {
        return switch (method) {
            case "trim" -> "AloftRt::trim(&(" + obj + "))";
            case "toLowerCase", "lower" -> "AloftRt::lower(&(" + obj + "))";
            case "toUpperCase", "upper" -> "AloftRt::upper(&(" + obj + "))";
            case "contains", "includes" -> "json!(AloftRt::contains(&(" + obj + "), &(" + (args.isEmpty() ? "json!(\"\")" : args.get(0)) + ")))";
            case "length", "size" -> "json!(AloftRt::len(&(" + obj + ")))";
            default -> {
                String cleanObj = obj.endsWith(".clone()") ? obj.substring(0, obj.length() - ".clone()".length()) : obj;
                if ("self".equals(cleanObj) || "me".equals(cleanObj) || classVarTypes.containsKey(cleanObj)) {
                    yield cleanObj + "." + method + "(" + String.join(", ", args) + ")";
                }
                // Direct method call on newly constructed struct or static type
                yield cleanObj + "." + method + "(" + String.join(", ", args) + ")";
            }
        };
    }

    private static String emitPrimary(
            AloftParser.PrimaryContext p,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        if (!__.isset(p)) return "Value::Null";
        if (__.isset(p.expression())) {
            return "(" + emitExpr(p.expression(), mode, locals, memberFields, classVarTypes, inCtor) + ")";
        }
        if (__.isset(p.literal())) {
            AloftParser.LiteralContext lit = p.literal();
            if (__.isset(lit.string())) return "json!(" + quote(unquote(lit.string().getText())) + ")";
            if (__.isset(lit.number())) return "json!(" + lit.number().getText() + ")";
            if (__.isset(lit.bool_literal())) return "json!(" + lit.bool_literal().getText().toLowerCase() + ")";
            if ("null".equals(lit.getText())) return "Value::Null";
        }
        if (__.isset(p.html_element())) {
            String raw = p.html_element().getText();
            String id = raw.startsWith("#") ? raw.substring(1) : raw;
            return "ctx.dom.get(" + quote(id) + ")";
        }
        if (__.isset(p.array())) {
            return emitArray(p.array(), mode, locals, memberFields, classVarTypes, inCtor);
        }
        if ("this".equals(p.getText())) return inCtor ? "me" : "self";
        if (__.isset(p.var_name())) {
            String name = p.var_name().getText();
            if (mode == Mode.FRONTEND_UPDATE && memberFields.contains(name) && !locals.contains(name)) {
                return "ctx.state.get(" + quote(name) + ")";
            }
            if (classVarTypes.containsKey(name)) return name;
            return name + ".clone()";
        }
        return "Value::Null";
    }

    private static String emitObjectLiteral(
            AloftParser.Object_literalContext obj,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        List<String> entries = new ArrayList<>();
        for (AloftParser.Object_entryContext e : obj.object_entry()) {
            String k = __.isset(e.property_name()) ? e.property_name().getText() : unquote(e.string().getText());
            AloftParser.Property_valueContext pv = e.property_value();
            String v;
            if (__.isset(pv.expression())) v = emitExpr(pv.expression(), mode, locals, memberFields, classVarTypes, inCtor);
            else if (__.isset(pv.object_literal())) v = emitObjectLiteral(pv.object_literal(), mode, locals, memberFields, classVarTypes, inCtor);
            else if (__.isset(pv.array())) v = emitArray(pv.array(), mode, locals, memberFields, classVarTypes, inCtor);
            else v = "json!(" + quote(unquote(pv.getText())) + ")";
            entries.add("(" + quote(k) + ", " + v + ")");
        }
        return "AloftRt::obj(vec![" + String.join(", ", entries) + "])";
    }

    private static String emitArray(
            AloftParser.ArrayContext arr,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        List<String> items = new ArrayList<>();
        for (AloftParser.Property_valueContext pv : arr.property_value()) {
            if (__.isset(pv.expression())) items.add(emitExpr(pv.expression(), mode, locals, memberFields, classVarTypes, inCtor));
            else if (__.isset(pv.object_literal())) items.add(emitObjectLiteral(pv.object_literal(), mode, locals, memberFields, classVarTypes, inCtor));
            else if (__.isset(pv.array())) items.add(emitArray(pv.array(), mode, locals, memberFields, classVarTypes, inCtor));
            else items.add("json!(" + quote(unquote(pv.getText())) + ")");
        }
        return "Value::Array(vec![" + String.join(", ", items) + "])";
    }

    private static String emitDeclInit(
            AloftParser.Declare_variableContext decl,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes
    ) {
        if (__.isset(decl.expression())) return emitExpr(decl.expression(), mode, locals, memberFields, classVarTypes, false);
        if (__.isset(decl.object_literal())) return emitObjectLiteral(decl.object_literal(), mode, locals, memberFields, classVarTypes, false);
        if (__.isset(decl.array())) return emitArray(decl.array(), mode, locals, memberFields, classVarTypes, false);
        return "Value::Null";
    }

    private static String detectNewClass(AloftParser.ExpressionContext expr) {
        if (expr instanceof AloftParser.NewExprContext n) {
            return n.var_name().getText();
        }
        return null;
    }

    private static List<String> emitArgs(
            AloftParser.Arg_listContext argList,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            Map<String, String> classVarTypes,
            boolean inCtor
    ) {
        List<String> out = new ArrayList<>();
        if (!__.isset(argList)) return out;
        for (AloftParser.Arg_itemContext item : argList.arg_item()) {
            if (__.isset(item.expression())) out.add(emitExpr(item.expression(), mode, locals, memberFields, classVarTypes, inCtor));
            else if (__.isset(item.object_literal())) out.add(emitObjectLiteral(item.object_literal(), mode, locals, memberFields, classVarTypes, inCtor));
            else if (__.isset(item.property())) {
                AloftParser.Property_valueContext pv = item.property().property_value();
                out.add(__.isset(pv.expression())
                        ? emitExpr(pv.expression(), mode, locals, memberFields, classVarTypes, inCtor)
                        : "json!(" + quote(unquote(pv.getText())) + ")");
            } else {
                out.add("Value::Null");
            }
        }
        return out;
    }

    private static List<String> extractParamNames(AloftParser.Var_argsContext args) {
        List<String> out = new ArrayList<>();
        if (!__.isset(args) || !__.isset(args.param_decl_items())) return out;
        for (AloftParser.Param_declContext p : args.param_decl_items().param_decl()) {
            out.add(__.isset(p.var_name()) ? p.var_name().getText() : p.html_element().getText().replace("#", "").replace("-", "_"));
        }
        return out;
    }

    private static String formatRustParams(List<String> params) {
        List<String> decls = new ArrayList<>();
        for (String p : params) decls.add(p + ": AloftVal");
        return String.join(", ", decls);
    }

    public static String quote(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    private static String unquote(String s) {
        if (s == null) return "";
        String t = s.trim();
        if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }
}
