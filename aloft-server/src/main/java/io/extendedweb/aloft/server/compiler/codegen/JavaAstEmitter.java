package io.extendedweb.aloft.server.compiler.codegen;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Transpiles Aloft universal {@code class} declarations and front-end/back-end {@code update}
 * / {@code ::callable} function ASTs into cleanly compilable Java 17/25 source code.
 */
public final class JavaAstEmitter {

    public enum Mode {
        UNIVERSAL_CLASS,
        FRONTEND_UPDATE,
        BACKEND_SERVER
    }

    private JavaAstEmitter() { }

    public static String emitUniversalClass(ClassAloftObject clazz, String packageName) {
        if (clazz == null || !(clazz.getContext() instanceof AloftParser.Class_declContext classCtx)) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(packageName).append(";\n\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftRt;\n");
        sb.append("import java.util.*;\n\n");
        sb.append("public class ").append(clazz.getName());
        if (clazz.getParentClassName() != null && !clazz.getParentClassName().isBlank()) {
            sb.append(" extends ").append(clazz.getParentClassName());
        }
        sb.append(" {\n\n");

        List<AloftParser.SyntaxContext> body = classCtx.curly_block().syntax();
        Set<String> declaredFields = new LinkedHashSet<>();

        // 1. Fields
        for (AloftParser.SyntaxContext stmt : body) {
            if (!__.isset(stmt.declare_variable())) continue;
            AloftParser.Declare_variableContext decl = stmt.declare_variable();
            if (__.isset(decl.query())) continue;
            AloftParser.VariableContext varCtx = decl.variable();
            if (!__.isset(varCtx)) continue;
            boolean isPrivate = __.isset(varCtx.private_named_multiple());
            AloftParser.Var_accessContext accessCtx = isPrivate ? varCtx.private_named_multiple().var_access() : varCtx.var_access();
            boolean isStatic = __.isset(accessCtx) && __.isset(accessCtx.static_field());
            AloftParser.Var_namesContext namesCtx = isPrivate ? varCtx.private_named_multiple().var_names() : varCtx.var_names();
            if (!__.isset(namesCtx)) continue;

            String init = emitDeclInit(decl, Mode.UNIVERSAL_CLASS, declaredFields);
            for (AloftParser.Var_nameContext vn : namesCtx.var_name()) {
                String name = vn.getText();
                declaredFields.add(name);
                sb.append("    public ").append(isStatic ? "static " : "").append("Object ")
                        .append(name).append(" = ").append(init).append(";\n");
            }
        }
        if (!declaredFields.isEmpty()) sb.append("\n");

        // 2. Constructors
        boolean hasCtor = false;
        for (AloftParser.SyntaxContext stmt : body) {
            if (!__.isset(stmt.constructor())) continue;
            hasCtor = true;
            AloftParser.ConstructorContext ctor = stmt.constructor();
            List<String> params = extractParamNames(ctor.var_args());
            sb.append("    public ").append(clazz.getName()).append("(").append(formatJavaParams(params)).append(") {\n");
            Set<String> scope = new LinkedHashSet<>(params);
            emitBlock(ctor.function_curly_block(), sb, "        ", Mode.UNIVERSAL_CLASS, scope, declaredFields, false);
            sb.append("    }\n\n");
        }
        if (!hasCtor) {
            sb.append("    public ").append(clazz.getName()).append("() { }\n\n");
        }

        // 3. Methods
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
            sb.append("    public ").append(isStatic ? "static " : "").append("Object ")
                    .append(methodName).append("(").append(formatJavaParams(params)).append(") {\n");
            Set<String> scope = new LinkedHashSet<>(params);
            boolean hasReturn = emitBlock(fn.function_curly_block(), sb, "        ", Mode.UNIVERSAL_CLASS, scope, declaredFields, false);
            if (!hasReturn) {
                sb.append("        return null;\n");
            }
            sb.append("    }\n\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    public static String emitFrontendUpdateMethod(AloftFunctionContainer fn, Set<String> stateVars) {
        StringBuilder sb = new StringBuilder();
        List<String> params = fn.getArgs() != null ? fn.getArgs() : Collections.emptyList();
        sb.append("    public void ").append(fn.getName()).append("(").append(formatJavaParams(params)).append(") {\n");
        Set<String> scope = new LinkedHashSet<>(params);
        emitBlock(fn.getBody(), sb, "        ", Mode.FRONTEND_UPDATE, scope, stateVars, true);
        sb.append("    }\n");
        return sb.toString();
    }

    public static String emitBackendUpdateMethod(String methodName, AloftFunctionContainer fn, Set<String> stateVars) {
        StringBuilder sb = new StringBuilder();
        List<String> params = fn.getArgs() != null ? fn.getArgs() : Collections.emptyList();
        List<String> fullParams = new ArrayList<>();
        fullParams.add("AloftDomRegistry dom");
        fullParams.add("AloftReactiveState state");
        for (String p : params) fullParams.add("Object " + p);
        sb.append("    private void ").append(methodName).append("(").append(String.join(", ", fullParams)).append(") {\n");
        Set<String> scope = new LinkedHashSet<>(params);
        emitBlock(fn.getBody(), sb, "        ", Mode.BACKEND_SERVER, scope, stateVars, true);
        sb.append("    }\n");
        return sb.toString();
    }

    public static String emitBackendCallableMethod(String methodName, AloftFunctionContainer fn, Set<String> stateVars) {
        StringBuilder sb = new StringBuilder();
        List<String> params = fn.getArgs() != null ? fn.getArgs() : Collections.emptyList();
        sb.append("    private Object ").append(methodName).append("(").append(formatJavaParams(params)).append(") {\n");
        Set<String> scope = new LinkedHashSet<>(params);
        boolean returned = emitBlock(fn.getBody(), sb, "        ", Mode.BACKEND_SERVER, scope, stateVars, false);
        if (!returned) sb.append("        return null;\n");
        sb.append("    }\n");
        return sb.toString();
    }

    public static boolean emitBlock(
            AloftParser.Function_curly_blockContext block,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            boolean isVoid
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
                    sb.append(indent).append("return ").append(emitExpr(ret.expression(), mode, locals, memberFields)).append(";\n");
                } else if (__.isset(ret.object_literal())) {
                    sb.append(indent).append("return ").append(emitObjectLiteral(ret.object_literal(), mode, locals, memberFields)).append(";\n");
                } else if (__.isset(ret.array())) {
                    sb.append(indent).append("return ").append(emitArray(ret.array(), mode, locals, memberFields)).append(";\n");
                } else if (__.isset(ret.component_tree())) {
                    sb.append(indent).append("return ").append(emitComponentTreeCall(ret.component_tree(), mode, locals, memberFields)).append(";\n");
                } else {
                    sb.append(indent).append("return null;\n");
                }
                endedWithReturn = true;
            } else if (__.isset(fs.declare_variable())) {
                AloftParser.Declare_variableContext dv = fs.declare_variable();
                if (__.isset(dv.query())) continue;
                AloftParser.Var_namesContext names = __.isset(dv.variable().private_named_multiple())
                        ? dv.variable().private_named_multiple().var_names()
                        : dv.variable().var_names();
                String val = emitDeclInit(dv, mode, locals, memberFields);
                for (AloftParser.Var_nameContext vn : names.var_name()) {
                    String name = vn.getText();
                    if (locals.add(name)) {
                        sb.append(indent).append("Object ").append(name).append(" = ").append(val).append(";\n");
                    } else {
                        sb.append(indent).append(name).append(" = ").append(val).append(";\n");
                    }
                }
            } else if (__.isset(fs.assign_variable())) {
                emitAssignment(fs.assign_variable(), sb, indent, mode, locals, memberFields);
            } else if (__.isset(fs.if_statement())) {
                emitIf(fs.if_statement(), sb, indent, mode, locals, memberFields, isVoid);
            } else if (__.isset(fs.loop_statement())) {
                emitLoop(fs.loop_statement(), sb, indent, mode, locals, memberFields, isVoid);
            } else if (__.isset(fs.break_statement())) {
                sb.append(indent).append("break;\n");
            } else if (__.isset(fs.continue_statement())) {
                sb.append(indent).append("continue;\n");
            } else if (__.isset(fs.goto_statement())) {
                AloftParser.Goto_statementContext gt = fs.goto_statement();
                String target;
                if (__.isset(gt.expression())) {
                    target = "AloftRt.str(" + emitExpr(gt.expression(), mode, locals, memberFields) + ")";
                } else if (__.isset(gt.string())) {
                    String raw = gt.string().getText();
                    if (raw.length() >= 2 && ((raw.startsWith("\"") && raw.endsWith("\"")) || (raw.startsWith("'") && raw.endsWith("'")))) {
                        raw = raw.substring(1, raw.length() - 1);
                    }
                    target = quote(raw);
                } else {
                    target = quote(gt.getChild(1).getText());
                }
                if (mode == Mode.FRONTEND_UPDATE) {
                    sb.append(indent).append("if (navigator != null) navigator.accept(").append(target).append(");\n");
                } else if (mode == Mode.BACKEND_SERVER) {
                    sb.append(indent).append("state.queueNavigate(").append(target).append(");\n");
                }
            } else if (__.isset(fs.expression_statement())) {
                sb.append(indent).append(emitExpr(fs.expression_statement().expression(), mode, locals, memberFields)).append(";\n");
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
            Set<String> memberFields
    ) {
        if (__.isset(av.query())) return;
        String rawLhs = av.assignable().getText().replace("->", ".");
        String op = av.assign_op().getText();
        String rhs = __.isset(av.expression()) ? emitExpr(av.expression(), mode, locals, memberFields)
                : (__.isset(av.object_literal()) ? emitObjectLiteral(av.object_literal(), mode, locals, memberFields)
                : (__.isset(av.array()) ? emitArray(av.array(), mode, locals, memberFields)
                : (__.isset(av.component_tree()) ? emitComponentTreeCall(av.component_tree(), mode, locals, memberFields) : "null")));

        if (rawLhs.startsWith("#")) {
            int dot = rawLhs.indexOf('.');
            if (dot > 1) {
                String id = rawLhs.substring(1, dot);
                String prop = rawLhs.substring(dot + 1);
                sb.append(indent).append("AloftRt.setProp(dom.get(").append(quote(id)).append("), ")
                        .append(quote(prop)).append(", ").append(rhs).append(");\n");
            }
            return;
        }
        if (rawLhs.contains(".")) {
            int lastDot = rawLhs.lastIndexOf('.');
            String target = rawLhs.substring(0, lastDot);
            String prop = rawLhs.substring(lastDot + 1);
            if ("this".equals(target) && (mode == Mode.FRONTEND_UPDATE || mode == Mode.BACKEND_SERVER)) {
                sb.append(indent).append("state.set(").append(quote(prop)).append(", ").append(rhs).append(");\n");
            } else if ("this".equals(target) && mode == Mode.UNIVERSAL_CLASS && memberFields.contains(prop)) {
                sb.append(indent).append("this.").append(prop).append(" = ").append(rhs).append(";\n");
            } else {
                sb.append(indent).append("AloftRt.setProp(").append(target).append(", ").append(quote(prop)).append(", ").append(rhs).append(");\n");
            }
            return;
        }
        if ((mode == Mode.FRONTEND_UPDATE || mode == Mode.BACKEND_SERVER) && memberFields.contains(rawLhs) && !locals.contains(rawLhs)) {
            sb.append(indent).append("state.set(").append(quote(rawLhs)).append(", ").append(rhs).append(");\n");
            return;
        }
        if ("+=".equals(op)) {
            sb.append(indent).append(rawLhs).append(" = AloftRt.add(").append(rawLhs).append(", ").append(rhs).append(");\n");
        } else if (locals.contains(rawLhs) || memberFields.contains(rawLhs)) {
            sb.append(indent).append(rawLhs).append(" = ").append(rhs).append(";\n");
        } else {
            locals.add(rawLhs);
            sb.append(indent).append("Object ").append(rawLhs).append(" = ").append(rhs).append(";\n");
        }
    }

    private static void emitIf(
            AloftParser.If_statementContext ctx,
            StringBuilder sb,
            String indent,
            Mode mode,
            Set<String> locals,
            Set<String> memberFields,
            boolean isVoid
    ) {
        List<AloftParser.Condition_exprContext> conds = ctx.condition_expr();
        List<AloftParser.Function_curly_blockContext> blocks = ctx.function_curly_block();
        sb.append(indent).append("if (AloftRt.truthy(").append(emitExpr(conds.get(0).expression(), mode, locals, memberFields)).append(")) {\n");
        emitBlock(blocks.get(0), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, isVoid);
        for (int i = 1; i < conds.size(); i++) {
            sb.append(indent).append("} else if (AloftRt.truthy(").append(emitExpr(conds.get(i).expression(), mode, locals, memberFields)).append(")) {\n");
            emitBlock(blocks.get(i), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, isVoid);
        }
        if (blocks.size() > conds.size()) {
            sb.append(indent).append("} else {\n");
            emitBlock(blocks.get(blocks.size() - 1), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, isVoid);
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
            boolean isVoid
    ) {
        if (__.isset(ctx.WHILE_KEYWORD()) || __.isset(ctx.UNTIL_KEYWORD())) {
            sb.append(indent).append("while (AloftRt.truthy(")
                    .append(emitExpr(ctx.condition_expr().expression(), mode, locals, memberFields)).append(")) {\n");
            emitBlock(ctx.function_curly_block(), sb, indent + "    ", mode, new LinkedHashSet<>(locals), memberFields, isVoid);
            sb.append(indent).append("}\n");
        }
    }

    public static String emitExpr(AloftParser.ExpressionContext ctx, Mode mode, Set<String> locals, Set<String> memberFields) {
        if (!__.isset(ctx)) return "null";
        if (ctx instanceof AloftParser.PrimaryExprContext p) {
            return emitPrimary(p.primary(), mode, locals, memberFields);
        }
        if (ctx instanceof AloftParser.UnaryExprContext u) {
            String op = u.getChild(0).getText();
            String inner = emitExpr(u.expression(), mode, locals, memberFields);
            if ("!".equals(op)) return "(!AloftRt.truthy(" + inner + "))";
            if ("-".equals(op)) return "(-AloftRt.num(" + inner + "))";
            return inner;
        }
        if (ctx instanceof AloftParser.NewExprContext n) {
            String cls = n.var_name().getText();
            List<String> args = emitArgs(n.arg_list(), mode, locals, memberFields);
            return "new " + cls + "(" + String.join(", ", args) + ")";
        }
        if (ctx instanceof AloftParser.MemberExprContext m) {
            if (m.expression() instanceof AloftParser.PrimaryExprContext pe
                    && __.isset(pe.primary().var_name())
                    && "Math".equals(pe.primary().var_name().getText())
                    && !locals.contains("Math") && !memberFields.contains("Math")) {
                return switch (m.var_name().getText()) {
                    case "PI" -> "AloftRt.PI";
                    case "E" -> "AloftRt.E";
                    case "TAU" -> "AloftRt.TAU";
                    default -> "null";
                };
            }
            String target = emitExpr(m.expression(), mode, locals, memberFields);
            String prop = m.var_name().getText();
            if ("this".equals(target) && (mode == Mode.FRONTEND_UPDATE || mode == Mode.BACKEND_SERVER)) {
                return "state.get(" + quote(prop) + ")";
            }
            if ("this".equals(target) && mode == Mode.UNIVERSAL_CLASS && memberFields.contains(prop)) {
                return "this." + prop;
            }
            return "AloftRt.prop(" + target + ", " + quote(prop) + ")";
        }
        if (ctx instanceof AloftParser.CallExprContext c) {
            List<String> args = emitArgs(c.arg_list(), mode, locals, memberFields);
            if (c.expression() instanceof AloftParser.MemberExprContext m) {
                if (m.expression() instanceof AloftParser.PrimaryExprContext pe
                        && __.isset(pe.primary().var_name())
                        && "Math".equals(pe.primary().var_name().getText())
                        && !locals.contains("Math") && !memberFields.contains("Math")) {
                    String mathCall = emitMathCall(m.var_name().getText(), args);
                    if (mathCall != null) return mathCall;
                }
                String obj = emitExpr(m.expression(), mode, locals, memberFields);
                String method = m.var_name().getText();
                return emitMethodCall(obj, method, args);
            }
            String callee = emitExpr(c.expression(), mode, locals, memberFields);
            String nativeCall = emitNativeCall(callee, args, mode);
            if (nativeCall != null) return nativeCall;
            return callee + "(" + String.join(", ", args) + ")";
        }
        if (ctx instanceof AloftParser.AdditiveExprContext a) {
            String l = emitExpr(a.expression(0), mode, locals, memberFields);
            String r = emitExpr(a.expression(1), mode, locals, memberFields);
            return "+".equals(a.getChild(1).getText()) ? "AloftRt.add(" + l + ", " + r + ")" : "AloftRt.sub(" + l + ", " + r + ")";
        }
        if (ctx instanceof AloftParser.MultiplicativeExprContext m) {
            String l = emitExpr(m.expression(0), mode, locals, memberFields);
            String r = emitExpr(m.expression(1), mode, locals, memberFields);
            String op = m.getChild(1).getText();
            return switch (op) {
                case "*" -> "AloftRt.mul(" + l + ", " + r + ")";
                case "/" -> "AloftRt.div(" + l + ", " + r + ")";
                default -> "AloftRt.mod(" + l + ", " + r + ")";
            };
        }
        if (ctx instanceof AloftParser.EqualityExprContext e) {
            String l = emitExpr(e.expression(0), mode, locals, memberFields);
            String r = emitExpr(e.expression(1), mode, locals, memberFields);
            String op = e.getChild(1).getText();
            return op.startsWith("!") ? "AloftRt.neq(" + l + ", " + r + ")" : "AloftRt.eq(" + l + ", " + r + ")";
        }
        if (ctx instanceof AloftParser.RelationalExprContext r) {
            String l = emitExpr(r.expression(0), mode, locals, memberFields);
            String ri = emitExpr(r.expression(1), mode, locals, memberFields);
            return switch (r.getChild(1).getText()) {
                case "<" -> "AloftRt.lt(" + l + ", " + ri + ")";
                case "<=" -> "AloftRt.lte(" + l + ", " + ri + ")";
                case ">" -> "AloftRt.gt(" + l + ", " + ri + ")";
                default -> "AloftRt.gte(" + l + ", " + ri + ")";
            };
        }
        if (ctx instanceof AloftParser.LogicalAndExprContext a) {
            return "(AloftRt.truthy(" + emitExpr(a.expression(0), mode, locals, memberFields)
                    + ") && AloftRt.truthy(" + emitExpr(a.expression(1), mode, locals, memberFields) + "))";
        }
        if (ctx instanceof AloftParser.LogicalOrExprContext o) {
            return "(AloftRt.truthy(" + emitExpr(o.expression(0), mode, locals, memberFields)
                    + ") || AloftRt.truthy(" + emitExpr(o.expression(1), mode, locals, memberFields) + "))";
        }
        if (ctx instanceof AloftParser.IssetCallExprContext isc) {
            String target = emitExpr(isc.expression(), mode, locals, memberFields);
            boolean neg = __.isset(isc.NOT());
            if (__.isset(isc.ISSET_KEYWORD())) {
                return neg ? "(" + target + " == null)" : "(" + target + " != null)";
            }
            return neg ? "(AloftRt.len(" + target + ") > 0)" : "(AloftRt.len(" + target + ") == 0)";
        }
        if (ctx instanceof AloftParser.PostfixIssetExprContext pis) {
            String target = emitExpr(pis.expression(), mode, locals, memberFields);
            boolean neg = __.isset(pis.NOT());
            if (__.isset(pis.ISSET_KEYWORD())) {
                return neg ? "(" + target + " == null)" : "(" + target + " != null)";
            }
            return neg ? "(AloftRt.len(" + target + ") > 0)" : "(AloftRt.len(" + target + ") == 0)";
        }
        if (ctx instanceof AloftParser.TernaryExprContext t) {
            return "(AloftRt.truthy(" + emitExpr(t.expression(0), mode, locals, memberFields) + ") ? "
                    + emitExpr(t.expression(1), mode, locals, memberFields) + " : "
                    + emitExpr(t.expression(2), mode, locals, memberFields) + ")";
        }
        return "null";
    }

    private static String emitMathCall(String fn, List<String> args) {
        String a0 = args.size() > 0 ? args.get(0) : "0";
        String a1 = args.size() > 1 ? args.get(1) : "0";
        String a2 = args.size() > 2 ? args.get(2) : "0";
        return switch (fn) {
            case "abs" -> "AloftRt.mathAbs(" + a0 + ")";
            case "floor" -> "AloftRt.mathFloor(" + a0 + ")";
            case "ceil" -> "AloftRt.mathCeil(" + a0 + ")";
            case "round" -> "AloftRt.mathRound(" + a0 + ")";
            case "trunc" -> "AloftRt.mathTrunc(" + a0 + ")";
            case "sign" -> "AloftRt.mathSign(" + a0 + ")";
            case "min" -> "AloftRt.mathMin(" + a0 + ", " + a1 + ")";
            case "max" -> "AloftRt.mathMax(" + a0 + ", " + a1 + ")";
            case "clamp" -> "AloftRt.mathClamp(" + a0 + ", " + a1 + ", " + a2 + ")";
            case "pow" -> "AloftRt.mathPow(" + a0 + ", " + a1 + ")";
            case "sqrt" -> "AloftRt.mathSqrt(" + a0 + ")";
            case "cbrt" -> "AloftRt.mathCbrt(" + a0 + ")";
            case "hypot" -> "AloftRt.mathHypot(" + a0 + ", " + a1 + ")";
            case "sin" -> "AloftRt.mathSin(" + a0 + ")";
            case "cos" -> "AloftRt.mathCos(" + a0 + ")";
            case "tan" -> "AloftRt.mathTan(" + a0 + ")";
            case "asin" -> "AloftRt.mathAsin(" + a0 + ")";
            case "acos" -> "AloftRt.mathAcos(" + a0 + ")";
            case "atan" -> "AloftRt.mathAtan(" + a0 + ")";
            case "atan2" -> "AloftRt.mathAtan2(" + a0 + ", " + a1 + ")";
            case "log" -> "AloftRt.mathLog(" + a0 + ")";
            case "log10" -> "AloftRt.mathLog10(" + a0 + ")";
            case "log2" -> "AloftRt.mathLog2(" + a0 + ")";
            case "exp" -> "AloftRt.mathExp(" + a0 + ")";
            case "random" -> "AloftRt.mathRandom()";
            case "randomInt" -> "AloftRt.mathRandomInt(" + a0 + ", " + a1 + ")";
            case "lerp" -> "AloftRt.mathLerp(" + a0 + ", " + a1 + ", " + a2 + ")";
            case "toRadians" -> "AloftRt.mathToRadians(" + a0 + ")";
            case "toDegrees" -> "AloftRt.mathToDegrees(" + a0 + ")";
            default -> null;
        };
    }

    private static String emitNativeCall(String callee, List<String> args, Mode mode) {
        String a0 = args.size() > 0 ? args.get(0) : "null";
        String a1 = args.size() > 1 ? args.get(1) : "null";
        String a2 = args.size() > 2 ? args.get(2) : "null";
        boolean hasState = (mode == Mode.BACKEND_SERVER || mode == Mode.FRONTEND_UPDATE);
        if (hasState) {
            switch (callee) {
                case "mount":
                    if (args.size() == 1) return "state.queueMount(\"#aloft-app\", AloftRt.str(" + a0 + "))";
                    if (args.size() >= 2) return "state.queueMount(AloftRt.str(" + a0 + "), AloftRt.str(" + a1 + "))";
                    break;
                case "unmount":
                    return "state.queueUnmount(AloftRt.str(" + a0 + "))";
                case "setSlot":
                    return "state.queueSlot(AloftRt.str(" + a0 + "), " + a1 + ")";
                case "clearSlot":
                    return "state.queueClearSlot(AloftRt.str(" + a0 + "))";
                case "show":
                    return "AloftRt.setProp(dom.get(AloftRt.str(" + a0 + ")), \"hidden\", false)";
                case "hide":
                    return "AloftRt.setProp(dom.get(AloftRt.str(" + a0 + ")), \"hidden\", true)";
                case "toggle":
                    return "AloftRt.setProp(dom.get(AloftRt.str(" + a0 + ")), \"hidden\", !AloftRt.truthy(AloftRt.prop(dom.get(AloftRt.str(" + a0 + ")), \"hidden\")))";
                case "setTitle":
                    return "state.queueTitle(AloftRt.str(" + a0 + "))";
                case "toast":
                    return "state.queueToast(\"\", AloftRt.str(" + a0 + "), " + (args.size() > 1 ? "AloftRt.str(" + a1 + ")" : "\"info\"") + ")";
                case "notify":
                    return "state.queueToast(AloftRt.str(" + a0 + "), AloftRt.str(" + a1 + "), " + (args.size() > 2 ? "AloftRt.str(" + a2 + ")" : "\"info\"") + ")";
                case "setState":
                    return "state.set(AloftRt.str(" + a0 + "), " + a1 + ")";
                case "getState":
                    return "state.get(AloftRt.str(" + a0 + "))";
                case "navigate", "redirect":
                    if (!args.isEmpty()) return "state.queueNavigate(AloftRt.str(" + a0 + "))";
                    break;
                case "login":
                    if (!args.isEmpty()) return "state.queueLogin(" + a0 + ")";
                    break;
                case "logout":
                    return "state.queueLogout()";
                default:
                    break;
            }
        }
        return switch (callee) {
            case "len" -> "AloftRt.len(" + a0 + ")";
            case "str" -> "AloftRt.str(" + a0 + ")";
            case "trim" -> "AloftRt.trim(" + a0 + ")";
            case "lower" -> "AloftRt.lower(" + a0 + ")";
            case "upper" -> "AloftRt.upper(" + a0 + ")";
            case "replace" -> "AloftRt.replace(" + a0 + ", " + a1 + ", " + a2 + ")";
            case "split" -> "AloftRt.split(" + a0 + ", " + a1 + ")";
            case "join" -> "AloftRt.join(" + a0 + ", " + a1 + ")";
            case "startsWith" -> "AloftRt.startsWith(" + a0 + ", " + a1 + ")";
            case "endsWith" -> "AloftRt.endsWith(" + a0 + ", " + a1 + ")";
            case "contains" -> "AloftRt.contains(" + a0 + ", " + a1 + ")";
            case "substr" -> args.size() >= 3
                    ? "AloftRt.substr(" + a0 + ", " + a1 + ", " + a2 + ")"
                    : "AloftRt.substr(" + a0 + ", " + a1 + ")";
            case "indexOf" -> "AloftRt.indexOf(" + a0 + ", " + a1 + ")";
            case "parseInt" -> "AloftRt.parseIntVal(" + a0 + ")";
            case "parseFloat" -> "AloftRt.parseFloatVal(" + a0 + ")";
            case "toFixed" -> "AloftRt.toFixed(" + a0 + ", " + a1 + ")";
            case "isNaN" -> "AloftRt.isNaNVal(" + a0 + ")";
            case "isFinite" -> "AloftRt.isFiniteVal(" + a0 + ")";
            case "push" -> "AloftRt.push(" + a0 + ", " + a1 + ")";
            case "pop" -> "AloftRt.pop(" + a0 + ")";
            case "slice" -> "AloftRt.slice(" + a0 + ", " + a1 + ", " + (args.size() > 2 ? a2 : "null") + ")";
            case "keys" -> "AloftRt.keys(" + a0 + ")";
            case "values" -> "AloftRt.values(" + a0 + ")";
            case "merge" -> "AloftRt.merge(" + a0 + ", " + a1 + ")";
            case "range" -> "AloftRt.range(" + a0 + ", " + a1 + ")";
            case "reverse" -> "AloftRt.reverse(" + a0 + ")";
            case "sort" -> "AloftRt.sort(" + a0 + ")";
            case "jsonEncode" -> "AloftRt.jsonEncode(" + a0 + ")";
            case "jsonDecode" -> "AloftRt.jsonDecode(" + a0 + ")";
            case "now" -> "AloftRt.now()";
            case "isoNow" -> "AloftRt.isoNow()";
            case "log", "print" -> "AloftRt.log(" + a0 + ")";
            default -> null;
        };
    }

    private static String emitMethodCall(String obj, String method, List<String> args) {
        return switch (method) {
            case "trim" -> "AloftRt.trim(" + obj + ")";
            case "toLowerCase", "lower" -> "AloftRt.lower(" + obj + ")";
            case "toUpperCase", "upper" -> "AloftRt.upper(" + obj + ")";
            case "contains", "includes" -> "AloftRt.contains(" + obj + ", " + (args.isEmpty() ? "\"\"" : args.get(0)) + ")";
            case "length", "size" -> "AloftRt.len(" + obj + ")";
            default -> {
                if ("this".equals(obj)) {
                    yield "this." + method + "(" + String.join(", ", args) + ")";
                }
                String extra = args.isEmpty() ? "" : ", " + String.join(", ", args);
                yield "AloftRt.invoke(" + obj + ", " + quote(method) + extra + ")";
            }
        };
    }

    private static String emitPrimary(AloftParser.PrimaryContext p, Mode mode, Set<String> locals, Set<String> memberFields) {
        if (!__.isset(p)) return "null";
        if (__.isset(p.expression())) {
            return "(" + emitExpr(p.expression(), mode, locals, memberFields) + ")";
        }
        if (__.isset(p.literal())) {
            AloftParser.LiteralContext lit = p.literal();
            if (__.isset(lit.string())) return quote(unquote(lit.string().getText()));
            if (__.isset(lit.number())) return lit.number().getText();
            if (__.isset(lit.bool_literal())) return lit.bool_literal().getText().toLowerCase();
            if ("null".equals(lit.getText())) return "null";
        }
        if (__.isset(p.html_element())) {
            String raw = p.html_element().getText();
            String id = raw.startsWith("#") ? raw.substring(1) : raw;
            return "dom.get(" + quote(id) + ")";
        }
        if (__.isset(p.array())) {
            return emitArray(p.array(), mode, locals, memberFields);
        }
        if ("this".equals(p.getText())) return "this";
        if (__.isset(p.var_name())) {
            String name = p.var_name().getText();
            if ((mode == Mode.FRONTEND_UPDATE || mode == Mode.BACKEND_SERVER) && memberFields.contains(name) && !locals.contains(name)) {
                return "state.get(" + quote(name) + ")";
            }
            return name;
        }
        return "null";
    }

    private static String emitObjectLiteral(AloftParser.Object_literalContext obj, Mode mode, Set<String> locals, Set<String> memberFields) {
        List<String> kv = new ArrayList<>();
        for (AloftParser.Object_entryContext e : obj.object_entry()) {
            String k = __.isset(e.property_name()) ? e.property_name().getText() : unquote(e.string().getText());
            kv.add(quote(k));
            AloftParser.Property_valueContext pv = e.property_value();
            if (__.isset(pv.expression())) kv.add(emitExpr(pv.expression(), mode, locals, memberFields));
            else if (__.isset(pv.object_literal())) kv.add(emitObjectLiteral(pv.object_literal(), mode, locals, memberFields));
            else if (__.isset(pv.array())) kv.add(emitArray(pv.array(), mode, locals, memberFields));
            else kv.add(quote(unquote(pv.getText())));
        }
        return "AloftRt.mapOf(" + String.join(", ", kv) + ")";
    }

    private static String emitArray(AloftParser.ArrayContext arr, Mode mode, Set<String> locals, Set<String> memberFields) {
        List<String> items = new ArrayList<>();
        for (AloftParser.Property_valueContext pv : arr.property_value()) {
            if (__.isset(pv.expression())) items.add(emitExpr(pv.expression(), mode, locals, memberFields));
            else if (__.isset(pv.object_literal())) items.add(emitObjectLiteral(pv.object_literal(), mode, locals, memberFields));
            else if (__.isset(pv.array())) items.add(emitArray(pv.array(), mode, locals, memberFields));
            else items.add(quote(unquote(pv.getText())));
        }
        return "AloftRt.listOf(" + String.join(", ", items) + ")";
    }

    private static String emitComponentTreeCall(AloftParser.Component_treeContext ct, Mode mode, Set<String> locals, Set<String> memberFields) {
        String name = ct.var_name().getText();
        List<String> args = new ArrayList<>();
        if (__.isset(ct.component_tree_args())) {
            for (AloftParser.Component_tree_argContext arg : ct.component_tree_args().component_tree_arg()) {
                if (__.isset(arg.expression())) args.add(emitExpr(arg.expression(), mode, locals, memberFields));
                else if (__.isset(arg.html_element())) args.add("dom.get(" + quote(arg.html_element().getText().replace("#", "")) + ")");
            }
        }
        return name + "(" + String.join(", ", args) + ")";
    }

    private static List<String> emitArgs(AloftParser.Arg_listContext argsCtx, Mode mode, Set<String> locals, Set<String> memberFields) {
        List<String> out = new ArrayList<>();
        if (!__.isset(argsCtx)) return out;
        for (AloftParser.Arg_itemContext item : argsCtx.arg_item()) {
            if (__.isset(item.expression())) out.add(emitExpr(item.expression(), mode, locals, memberFields));
            else if (__.isset(item.object_literal())) out.add(emitObjectLiteral(item.object_literal(), mode, locals, memberFields));
            else if (__.isset(item.property())) {
                AloftParser.Property_valueContext pv = item.property().property_value();
                out.add(__.isset(pv.expression()) ? emitExpr(pv.expression(), mode, locals, memberFields) : quote(unquote(pv.getText())));
            }
        }
        return out;
    }

    private static String emitDeclInit(AloftParser.Declare_variableContext decl, Mode mode, Set<String> memberFields) {
        return emitDeclInit(decl, mode, Collections.emptySet(), memberFields);
    }

    private static String emitDeclInit(AloftParser.Declare_variableContext decl, Mode mode, Set<String> locals, Set<String> memberFields) {
        if (__.isset(decl.expression())) return emitExpr(decl.expression(), mode, locals, memberFields);
        if (__.isset(decl.object_literal())) return emitObjectLiteral(decl.object_literal(), mode, locals, memberFields);
        if (__.isset(decl.array())) return emitArray(decl.array(), mode, locals, memberFields);
        if (__.isset(decl.component_tree())) return emitComponentTreeCall(decl.component_tree(), mode, locals, memberFields);
        return "null";
    }

    public static List<String> extractParamNames(AloftParser.Var_argsContext argsCtx) {
        List<String> params = new ArrayList<>();
        if (!__.isset(argsCtx) || !__.isset(argsCtx.param_decl_items())) return params;
        for (AloftParser.Param_declContext p : argsCtx.param_decl_items().param_decl()) {
            params.add(__.isset(p.var_name()) ? p.var_name().getText() : p.html_element().getText().replace("#", "").replace("-", "_"));
        }
        return params;
    }

    private static String formatJavaParams(List<String> params) {
        List<String> out = new ArrayList<>();
        for (String p : params) out.add("Object " + p);
        return String.join(", ", out);
    }

    public static String quote(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    private static String unquote(String raw) {
        if (raw == null || raw.length() < 2) return raw == null ? "" : raw;
        char f = raw.charAt(0), l = raw.charAt(raw.length() - 1);
        if ((f == '"' && l == '"') || (f == '\'' && l == '\'')) return raw.substring(1, raw.length() - 1);
        return raw;
    }
}
