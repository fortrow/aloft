package io.extendedweb.aloft.server.compiler.runtime;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftQuery;
import io.extendedweb.aloft.lib.lang.structure.AloftQuery;
import io.extendedweb.aloft.lib.model.AloftModelCollection;
import io.extendedweb.aloft.lib.model.AloftModelObject;
import io.extendedweb.aloft.lib.modules.AloftModuleClass;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.base.http.engine.AloftSessionManager;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ComponentAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.PageAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Server-side AST execution engine for compiled {@code CallableClassName::callable} and
 * internal {@code callable} endpoints. Executes compiled Laravel-style {@link _AloftModel}
 * operations, standalone & class-scoped {@link _AloftQuery} calls, and universal class
 * helpers against a live JFlux 1.2.1 {@link Db}.
 */
public class AloftCallableRuntime {

    private static final class ReturnSignal extends RuntimeException {
        final Object value;
        ReturnSignal(Object value) {
            super(null, null, false, false);
            this.value = value;
        }
    }

    private static final class UpdateContext {
        final Map<String, Object> state;
        final Map<String, Object> stateDiff = new LinkedHashMap<>();
        final Map<String, Object> staticState = new LinkedHashMap<>();
        final java.util.Set<String> declaredStaticKeys = new java.util.LinkedHashSet<>();
        final Map<String, Map<String, Object>> domInput;
        final Map<String, Map<String, Object>> domMutations = new LinkedHashMap<>();
        final List<Map<String, String>> pendingMounts = new ArrayList<>();
        String pendingNavigate;
        Object pendingLoginUser;
        boolean pendingLogout;

        UpdateContext(Map<String, Object> initialState, Map<String, Map<String, Object>> domInput,
                      java.util.Collection<String> staticKeys) {
            this.state = new LinkedHashMap<>();
            if (initialState != null) this.state.putAll(initialState);
            this.domInput = domInput != null ? domInput : new LinkedHashMap<>();
            if (staticKeys != null) this.declaredStaticKeys.addAll(staticKeys);
        }

        void setState(String key, Object val) {
            this.state.put(key, val);
            this.stateDiff.put(key, val);
            if (declaredStaticKeys.contains(key)) {
                this.staticState.put(key, val);
            }
        }

        void setStatic(String key, Object val) {
            if (key == null || key.isBlank()) return;
            this.declaredStaticKeys.add(key);
            this.staticState.put(key, val);
            this.state.put(key, val);
            this.stateDiff.put(key, val);
        }

        void captureModelStatic(Object obj) {
            if (obj instanceof AloftModelObject rec && rec.getModel() != null) {
                Map<String, Object> extracted = rec.getModel().extractStaticValues(rec);
                if (!extracted.isEmpty()) {
                    this.staticState.putAll(extracted);
                }
            }
        }

        void queueMount(String target, String component) {
            if (component == null || component.isBlank()) return;
            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("target", (target == null || target.isBlank()) ? "#aloft-app" : target.trim());
            entry.put("component", component.trim());
            this.pendingMounts.add(entry);
        }

        void setDomProp(String id, String prop, Object val) {
            domMutations.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(prop, val);
        }

        Object getDomProp(String id, String prop) {
            Map<String, Object> mutated = domMutations.get(id);
            if (mutated != null && mutated.containsKey(prop)) return mutated.get(prop);
            Map<String, Object> in = domInput.get(id);
            if (in != null && in.containsKey(prop)) return in.get(prop);
            return "";
        }
    }

    private static final class DomNodeRef {
        final String id;
        DomNodeRef(String id) { this.id = id; }
    }

    private static final class UniversalInstance {
        final ClassAloftObject clazz;
        final Map<String, Object> fields = new LinkedHashMap<>();
        UniversalInstance(ClassAloftObject clazz) { this.clazz = clazz; }
    }

    private final CompiledObjectsRegister register;
    private final Db db;
    private final Map<String, _AloftModel> models = new LinkedHashMap<>();
    private final AloftQuery globalQueries;
    private volatile AloftModuleRegistry moduleRegistry;

    public AloftCallableRuntime(CompiledObjectsRegister register, Db db) {
        this(register, db, null, null);
    }

    public AloftCallableRuntime(CompiledObjectsRegister register, Db db, AloftSessionManager sessionManager) {
        this(register, db, sessionManager, null);
    }

    public AloftCallableRuntime(CompiledObjectsRegister register, Db db, AloftSessionManager sessionManager, AloftModuleRegistry moduleRegistry) {
        this.register = register;
        this.db = db;
        this.moduleRegistry = moduleRegistry;
        if (register != null) {
            for (ModelAloftObject m : register.getAllModels()) {
                _AloftModel built = m.buildModel(db);
                models.put(m.modelName(), built);
                if (sessionManager != null) {
                    sessionManager.attachModel(built);
                }
                for (AloftStaticListener sl : m.getStaticListeners()) {
                    built.onStaticChange(sl.getFieldName(), evt -> {
                        Map<String, Object> env = new LinkedHashMap<>();
                        List<String> ps = sl.getParams();
                        if (!ps.isEmpty()) env.put(ps.get(0), evt.newValue());
                        if (ps.size() >= 2) env.put(ps.get(1), evt.oldValue());
                        env.put("value", evt.newValue());
                        env.put("previous", evt.oldValue());
                        try {
                            executeBlock(sl.getBody(), env);
                        } catch (ReturnSignal ignored) { }
                    });
                }
            }
            this.globalQueries = register.buildQueryRegistry(db);
        } else {
            this.globalQueries = new AloftQuery("global", db);
        }
    }

    public void setModuleRegistry(AloftModuleRegistry moduleRegistry) {
        this.moduleRegistry = moduleRegistry;
    }

    public AloftModuleRegistry getModuleRegistry() {
        return moduleRegistry;
    }

    public Db getDb() { return db; }
    public _AloftModel getModel(String name) { return models.get(name); }
    public AloftQuery getGlobalQueries() { return globalQueries; }

    /**
     * Migrates all compiled models on the active JFlux DB connection.
     */
    public void migrateAllModels() {
        if (db == null) return;
        for (_AloftModel m : models.values()) {
            m.migrate(db);
        }
    }

    /**
     * Invokes a compiled {@code CallableClassName::callable} or internal {@code callable} function.
     */
    public Object invoke(String targetName, String fnName, List<Object> args) {
        AloftFunctionContainer fn = resolveCallableFunction(targetName, fnName);
        if (fn == null) {
            throw new IllegalArgumentException("Callable function '" + targetName + "::" + fnName + "' not found.");
        }
        return executeFunction(fn, args, null);
    }

    public String invokeJson(String targetName, String fnName, List<Object> args) {
        Object result = invoke(targetName, fnName, args);
        return serializeToJson(result);
    }

    /**
     * Executes a back-end {@code update} function on the server, returning dynamic state
     * mutations ({@code this.*}), DOM mutations ({@code #id.*}), and any returned
     * validation/status payload so the client runtime applies them cleanly.
     */
    public Map<String, _AloftModel> getModels() { return java.util.Collections.unmodifiableMap(models); }

    public Map<String, Long> getStaticVersions() {
        Map<String, Long> versions = new LinkedHashMap<>();
        for (Map.Entry<String, _AloftModel> e : models.entrySet()) {
            if (!e.getValue().getStaticFields().isEmpty()) {
                versions.put(e.getKey(), e.getValue().getStaticRevision());
            }
        }
        return versions;
    }

    public Map<String, Object> invokeUpdate(String ownerName, String fnName, List<Object> args,
                                            Map<String, Map<String, Object>> domInput,
                                            Map<String, Object> clientState) {
        return invokeUpdate(ownerName, fnName, args, domInput, clientState, null, null);
    }

    public Map<String, Object> invokeUpdate(String ownerName, String fnName, List<Object> args,
                                            Map<String, Map<String, Object>> domInput,
                                            Map<String, Object> clientState,
                                            AloftSessionManager sessionManager,
                                            AloftSessionManager.AloftSession session) {
        AloftFunctionContainer fn = resolveUpdateFunction(ownerName, fnName);
        if (fn == null) {
            throw new IllegalArgumentException("Update function '" + ownerName + "." + fnName + "' not found.");
        }
        java.util.Set<String> declaredStatics = collectDeclaredStaticVars(ownerName);
        UpdateContext uctx = new UpdateContext(clientState, domInput, declaredStatics);
        if (session != null) AloftSessionManager.setActiveSession(session);
        _AloftModel.beginStaticChangeCapture();
        List<_AloftModel.StaticChangeEvent> staticEvents;
        try {
            executeFunction(fn, args, null, uctx);
        } finally {
            staticEvents = _AloftModel.endStaticChangeCapture();
            AloftSessionManager.clearActiveSession();
        }

        LinkedHashMap<String, Object> response = new LinkedHashMap<>();
        response.put("ok", true);
        response.put("state", uctx.stateDiff);
        response.put("dom", uctx.domMutations);
        if (!uctx.pendingMounts.isEmpty()) {
            response.put("mounts", uctx.pendingMounts);
        }
        if (uctx.pendingNavigate != null) {
            response.put("navigate", uctx.pendingNavigate);
        }
        if (uctx.pendingLogout) {
            if (sessionManager != null && session != null) sessionManager.logout(session);
            response.put("authenticated", false);
            response.put("clearSession", true);
        } else if (uctx.pendingLoginUser != null) {
            if (sessionManager != null && session != null) {
                if (uctx.pendingLoginUser instanceof AloftModelObject rec) {
                    sessionManager.login(session, rec);
                    uctx.captureModelStatic(rec);
                } else if (uctx.pendingLoginUser instanceof Map<?, ?> m) {
                    sessionManager.login(session, m.get("id"),
                            m.get("email") != null ? String.valueOf(m.get("email")) : null,
                            m.get("role") != null ? String.valueOf(m.get("role")) : "member",
                            uctx.staticState);
                } else {
                    sessionManager.login(session, uctx.pendingLoginUser, null, "member", uctx.staticState);
                }
            }
            response.put("authenticated", true);
        }
        if (!staticEvents.isEmpty()) {
            List<Map<String, Object>> evts = new ArrayList<>();
            for (_AloftModel.StaticChangeEvent evt : staticEvents) {
                Map<String, Object> em = evt.toMap();
                if (session != null) {
                    em.put("version", session.getStaticRevision(evt.modelName()));
                }
                evts.add(em);
                uctx.staticState.put(evt.key(), evt.newValue());
                uctx.staticState.put(evt.fieldName(), evt.newValue());
            }
            response.put("staticUpdated", evts);
            if (session != null) session.drainPendingStaticUpdates(); // Already delivered directly in this response
        }
        if (!uctx.staticState.isEmpty()) {
            response.put("staticState", uctx.staticState);
        }
        Map<String, Long> versions = session != null
                ? session.getAllStaticRevisions(getStaticVersions().keySet())
                : getStaticVersions();
        if (!versions.isEmpty()) {
            response.put("staticVersions", versions);
        }
        return response;
    }

    public String invokeUpdateJson(String ownerName, String fnName, List<Object> args,
                                   Map<String, Map<String, Object>> domInput,
                                   Map<String, Object> clientState,
                                   AloftSessionManager sessionManager,
                                   AloftSessionManager.AloftSession session) {
        return serializeToJson(invokeUpdate(ownerName, fnName, args, domInput, clientState, sessionManager, session));
    }

    private java.util.Set<String> collectDeclaredStaticVars(String ownerName) {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        if (register == null) return keys;
        ComponentAloftObject comp = register.getComponentObject(ownerName);
        if (comp != null) {
            for (var v : comp.getDeclaredVariables()) {
                if (v.isStatic()) keys.add(v.getIdentifier());
            }
        }
        PageAloftObject page = register.getPage(ownerName);
        if (page != null) {
            for (var v : page.getDeclaredVariables()) {
                if (v.isStatic()) keys.add(v.getIdentifier());
            }
        }
        for (_AloftModel m : models.values()) {
            for (String f : m.getStaticFields()) {
                keys.add(m.getName() + "." + f);
                keys.add(f);
            }
        }
        return keys;
    }

    public String invokeUpdateJson(String ownerName, String fnName, List<Object> args,
                                   Map<String, Map<String, Object>> domInput,
                                   Map<String, Object> clientState) {
        return serializeToJson(invokeUpdate(ownerName, fnName, args, domInput, clientState));
    }

    public AloftFunctionContainer resolveUpdateFunction(String ownerName, String fnName) {
        if (register == null || ownerName == null || fnName == null) return null;
        ComponentAloftObject comp = register.getComponentObject(ownerName);
        if (comp != null) {
            for (AloftFunctionContainer fn : comp.getUpdateFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
            for (AloftFunctionContainer fn : comp.getSlotFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        PageAloftObject page = register.getPage(ownerName);
        if (page != null) {
            for (AloftFunctionContainer fn : page.getUpdateFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
            for (AloftFunctionContainer fn : page.getSlotFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        return null;
    }

    public AloftFunctionContainer resolveCallableFunction(String targetName, String fnName) {
        if (register == null || targetName == null || fnName == null) return null;

        // 1. Attached or native callable method on a `::callable TargetName`
        var callableObj = register.getCallable(targetName);
        if (callableObj != null) {
            for (AloftFunctionContainer fn : callableObj.getAttachedFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
            for (AloftFunctionContainer fn : callableObj.getFunctionContainers()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        // 2. Native callable method on a universal class
        ClassAloftObject clazz = register.getClassObject(targetName);
        if (clazz != null) {
            for (AloftFunctionContainer fn : clazz.getFunctionContainers()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        // 2. Internal callable on a component
        ComponentAloftObject comp = register.getComponentObject(targetName);
        if (comp != null) {
            for (AloftFunctionContainer fn : comp.getCallableFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        // 3. Internal callable on a page
        PageAloftObject page = register.getPage(targetName);
        if (page != null) {
            for (AloftFunctionContainer fn : page.getCallableFunctions()) {
                if (fnName.equals(fn.getName())) return fn;
            }
        }
        return null;
    }

    private Object executeFunction(AloftFunctionContainer fn, List<Object> args, UniversalInstance self) {
        return executeFunction(fn, args, self, null);
    }

    private Object executeFunction(AloftFunctionContainer fn, List<Object> args, UniversalInstance self, UpdateContext uctx) {
        Map<String, Object> env = new LinkedHashMap<>();
        if (self != null) env.put("this", self);
        else if (uctx != null) env.put("this", uctx);
        if (uctx != null) env.put("__uctx__", uctx);
        List<String> paramNames = fn.getArgs();
        for (int i = 0; i < paramNames.size(); i++) {
            String pName = paramNames.get(i);
            if (pName == null) continue;
            env.put(pName, (args != null && i < args.size()) ? args.get(i) : null);
        }
        try {
            executeBlock(fn.getBody(), env);
            return null;
        } catch (ReturnSignal ret) {
            return ret.value;
        }
    }

    private void executeBlock(AloftParser.Function_curly_blockContext block, Map<String, Object> env) {
        if (!__.isset(block)) return;
        for (AloftParser.Function_syntaxContext fs : block.function_syntax()) {
            if (__.isset(fs.return_statement())) {
                AloftParser.Return_statementContext ret = fs.return_statement();
                Object val = null;
                if (__.isset(ret.expression())) val = evalExpr(ret.expression(), env);
                else if (__.isset(ret.component_tree())) val = evalComponentTreeAsCall(ret.component_tree(), env);
                else if (__.isset(ret.object_literal())) val = evalObjectLiteral(ret.object_literal(), env);
                else if (__.isset(ret.array())) val = evalArray(ret.array(), env);
                throw new ReturnSignal(val);
            } else if (__.isset(fs.declare_variable())) {
                AloftParser.Declare_variableContext dv = fs.declare_variable();
                Object val = null;
                if (__.isset(dv.expression())) val = evalExpr(dv.expression(), env);
                else if (__.isset(dv.component_tree())) val = evalComponentTreeAsCall(dv.component_tree(), env);
                else if (__.isset(dv.object_literal())) val = evalObjectLiteral(dv.object_literal(), env);
                else if (__.isset(dv.array())) val = evalArray(dv.array(), env);
                AloftParser.Var_namesContext names = __.isset(dv.variable().private_named_multiple())
                        ? dv.variable().private_named_multiple().var_names()
                        : dv.variable().var_names();
                for (AloftParser.Var_nameContext vn : names.var_name()) {
                    env.put(vn.getText(), val);
                }
            } else if (__.isset(fs.assign_variable())) {
                AloftParser.Assign_variableContext av = fs.assign_variable();
                Object val = null;
                if (__.isset(av.expression())) val = evalExpr(av.expression(), env);
                else if (__.isset(av.component_tree())) val = evalComponentTreeAsCall(av.component_tree(), env);
                else if (__.isset(av.object_literal())) val = evalObjectLiteral(av.object_literal(), env);
                else if (__.isset(av.array())) val = evalArray(av.array(), env);
                String lhs = av.assignable().getText();
                if (lhs.startsWith("this.") && env.get("this") instanceof UniversalInstance inst) {
                    inst.fields.put(lhs.substring(5), val);
                } else if (lhs.startsWith("this.") && env.get("this") instanceof UpdateContext uctx) {
                    uctx.setState(lhs.substring(5), val);
                } else if (lhs.startsWith("#") && lhs.contains(".") && env.get("__uctx__") instanceof UpdateContext uctx) {
                    int dot = lhs.indexOf('.');
                    uctx.setDomProp(lhs.substring(1, dot), lhs.substring(dot + 1), val);
                } else {
                    env.put(lhs, val);
                }
            } else if (__.isset(fs.goto_statement())) {
                if (env.get("__uctx__") instanceof UpdateContext uctx) {
                    AloftParser.Goto_statementContext gs = fs.goto_statement();
                    String target = __.isset(gs.string()) ? unquote(gs.string().getText())
                            : (__.isset(gs.path()) ? gs.path().getText()
                            : String.valueOf(evalExpr(gs.expression(), env)));
                    uctx.pendingNavigate = target;
                }
            } else if (__.isset(fs.if_statement())) {
                executeIf(fs.if_statement(), env);
            } else if (__.isset(fs.expression_statement())) {
                evalExpr(fs.expression_statement().expression(), env);
            }
        }
    }

    private void executeIf(AloftParser.If_statementContext ifCtx, Map<String, Object> env) {
        List<AloftParser.Condition_exprContext> conds = ifCtx.condition_expr();
        List<AloftParser.Function_curly_blockContext> blocks = ifCtx.function_curly_block();
        for (int i = 0; i < conds.size(); i++) {
            if (isTruthy(evalExpr(conds.get(i).expression(), env))) {
                executeBlock(blocks.get(i), env);
                return;
            }
        }
        if (blocks.size() > conds.size()) {
            executeBlock(blocks.get(blocks.size() - 1), env);
        }
    }

    private Object evalExpr(AloftParser.ExpressionContext ctx, Map<String, Object> env) {
        if (ctx == null) return null;
        if (ctx instanceof AloftParser.PrimaryExprContext p) {
            return evalPrimary(p.primary(), env);
        }
        if (ctx instanceof AloftParser.CallExprContext c) {
            return evalCall(c, env);
        }
        if (ctx instanceof AloftParser.MemberExprContext m) {
            Object recv = evalExpr(m.expression(), env);
            String prop = m.var_name().getText();
            return readProperty(recv, prop, env);
        }
        if (ctx instanceof AloftParser.StaticMemberExprContext sm) {
            Object recv = evalExpr(sm.expression(), env);
            return readProperty(recv, sm.var_name().getText(), env);
        }
        if (ctx instanceof AloftParser.UnaryExprContext un) {
            String op = un.getChild(0).getText();
            Object v = evalExpr(un.expression(), env);
            if ("!".equals(op)) return !isTruthy(v);
            if ("-".equals(op) && v instanceof Number n) return -n.doubleValue();
            return v;
        }
        if (ctx instanceof AloftParser.IssetCallExprContext isc) {
            Object v = evalExpr(isc.expression(), env);
            boolean neg = __.isset(isc.NOT());
            boolean res = __.isset(isc.ISSET_KEYWORD())
                    ? (v != null)
                    : (v == null || (v instanceof String s && s.isBlank()) || (v instanceof List<?> l && l.isEmpty()));
            return neg ? !res : res;
        }
        if (ctx instanceof AloftParser.PostfixIssetExprContext pis) {
            Object v = evalExpr(pis.expression(), env);
            boolean neg = __.isset(pis.NOT());
            boolean res = __.isset(pis.ISSET_KEYWORD())
                    ? (v != null)
                    : (v == null || (v instanceof String s && s.isBlank()));
            return neg ? !res : res;
        }
        if (ctx instanceof AloftParser.NewExprContext ne) {
            String className = ne.var_name().getText();
            ClassAloftObject clazz = register != null ? register.getClassObject(className) : null;
            if (clazz == null) throw new IllegalArgumentException("Unknown class '" + className + "'.");
            return new UniversalInstance(clazz);
        }
        if (ctx instanceof AloftParser.AdditiveExprContext add) {
            Object l = evalExpr(add.expression(0), env);
            Object r = evalExpr(add.expression(1), env);
            String op = add.getChild(1).getText();
            if ("+".equals(op)) {
                if (l instanceof String || r instanceof String) return String.valueOf(l) + String.valueOf(r);
                if (l instanceof Number ln && r instanceof Number rn) return ln.doubleValue() + rn.doubleValue();
            } else if ("-".equals(op) && l instanceof Number ln && r instanceof Number rn) {
                return ln.doubleValue() - rn.doubleValue();
            }
            return null;
        }
        if (ctx instanceof AloftParser.MultiplicativeExprContext mul) {
            Object l = evalExpr(mul.expression(0), env);
            Object r = evalExpr(mul.expression(1), env);
            String op = mul.getChild(1).getText();
            if (l instanceof Number ln && r instanceof Number rn) {
                return switch (op) {
                    case "*" -> ln.doubleValue() * rn.doubleValue();
                    case "/" -> rn.doubleValue() == 0 ? 0 : ln.doubleValue() / rn.doubleValue();
                    case "%" -> ln.doubleValue() % rn.doubleValue();
                    default -> 0;
                };
            }
            return null;
        }
        if (ctx instanceof AloftParser.RelationalExprContext rel) {
            Object l = evalExpr(rel.expression(0), env);
            Object r = evalExpr(rel.expression(1), env);
            String op = rel.getChild(1).getText();
            if (l instanceof Number ln && r instanceof Number rn) {
                return switch (op) {
                    case "<" -> ln.doubleValue() < rn.doubleValue();
                    case "<=" -> ln.doubleValue() <= rn.doubleValue();
                    case ">" -> ln.doubleValue() > rn.doubleValue();
                    case ">=" -> ln.doubleValue() >= rn.doubleValue();
                    default -> false;
                };
            }
            return false;
        }
        if (ctx instanceof AloftParser.EqualityExprContext eq) {
            Object l = evalExpr(eq.expression(0), env);
            Object r = evalExpr(eq.expression(1), env);
            String op = eq.getChild(1).getText();
            boolean same = Objects.equals(l, r) || (l != null && r != null && String.valueOf(l).equals(String.valueOf(r)));
            return (op.startsWith("!")) ? !same : same;
        }
        if (ctx instanceof AloftParser.LogicalAndExprContext and) {
            return isTruthy(evalExpr(and.expression(0), env)) && isTruthy(evalExpr(and.expression(1), env));
        }
        if (ctx instanceof AloftParser.LogicalOrExprContext or) {
            return isTruthy(evalExpr(or.expression(0), env)) || isTruthy(evalExpr(or.expression(1), env));
        }
        if (ctx instanceof AloftParser.TernaryExprContext ter) {
            return isTruthy(evalExpr(ter.expression(0), env))
                    ? evalExpr(ter.expression(1), env)
                    : evalExpr(ter.expression(2), env);
        }
        return null;
    }

    private Object evalCall(AloftParser.CallExprContext c, Map<String, Object> env) {
        List<Object> argVals = new ArrayList<>();
        if (__.isset(c.arg_list())) {
            for (AloftParser.Arg_itemContext item : c.arg_list().arg_item()) {
                if (__.isset(item.expression())) {
                    argVals.add(evalExpr(item.expression(), env));
                } else if (__.isset(item.object_literal())) {
                    argVals.add(evalObjectLiteral(item.object_literal(), env));
                } else if (__.isset(item.property())) {
                    // named arg passed as map entry
                    Map<String, Object> named = new LinkedHashMap<>();
                    named.put(item.property().property_name().getText(), evalPropValue(item.property().property_value(), env));
                    argVals.add(named);
                }
            }
        }

        // 1. Direct function call: mount(), navigate(), setStatic(), or compiled query
        if (c.expression() instanceof AloftParser.PrimaryExprContext p && __.isset(p.primary().var_name())) {
            String fnName = p.primary().var_name().getText();
            if ("mount".equals(fnName) && env.get("__uctx__") instanceof UpdateContext uctx) {
                if (argVals.size() == 1) {
                    uctx.queueMount("#aloft-app", String.valueOf(argVals.get(0)));
                } else if (argVals.size() >= 2) {
                    String a0 = argVals.get(0) instanceof DomNodeRef d ? "#" + d.id : String.valueOf(argVals.get(0));
                    String a1 = argVals.get(1) instanceof DomNodeRef d ? "#" + d.id : String.valueOf(argVals.get(1));
                    if (a1.startsWith("#") || a1.startsWith(".")) uctx.queueMount(a1, a0);
                    else uctx.queueMount(a0, a1);
                }
                return null;
            }
            if ("navigate".equals(fnName) && !argVals.isEmpty() && env.get("__uctx__") instanceof UpdateContext uctx) {
                uctx.pendingNavigate = String.valueOf(argVals.get(0));
                return null;
            }
            if ("login".equals(fnName) && !argVals.isEmpty() && env.get("__uctx__") instanceof UpdateContext uctx) {
                uctx.pendingLoginUser = argVals.get(0);
                uctx.pendingLogout = false;
                uctx.captureModelStatic(argVals.get(0));
                return Boolean.TRUE;
            }
            if ("logout".equals(fnName) && env.get("__uctx__") instanceof UpdateContext uctx) {
                uctx.pendingLogout = true;
                uctx.pendingLoginUser = null;
                return Boolean.TRUE;
            }
            if (("setStatic".equals(fnName) || "cacheState".equals(fnName)) && argVals.size() >= 2 && env.get("__uctx__") instanceof UpdateContext uctx) {
                uctx.setStatic(String.valueOf(argVals.get(0)), argVals.get(1));
                return argVals.get(1);
            }
            if (globalQueries.has(fnName)) {
                Object res = globalQueries.call(fnName, db, argVals.toArray());
                if (env.get("__uctx__") instanceof UpdateContext uctx) uctx.captureModelStatic(res);
                return res;
            }
            throw new IllegalArgumentException("Unknown server function or query '" + fnName + "'.");
        }

        // 2. Method call on receiver (Model, UniversalInstance, String, QuerySet class)
        if (c.expression() instanceof AloftParser.MemberExprContext m) {
            String methodName = m.var_name().getText();
            Object recv = evalExpr(m.expression(), env);
            Object res = invokeMethodOnReceiver(recv, methodName, argVals);
            if (env.get("__uctx__") instanceof UpdateContext uctx) uctx.captureModelStatic(res);
            return res;
        }
        return null;
    }

    /**
     * Evaluates a bare {@code fnName(arg1, arg2)} call on the RHS of an assignment/declaration/return
     * (which shares grammar syntax with {@code component_tree}).
     */
    private Object evalComponentTreeAsCall(AloftParser.Component_treeContext ct, Map<String, Object> env) {
        String fnName = ct.var_name().getText();
        List<Object> argVals = new ArrayList<>();
        if (__.isset(ct.component_tree_args())) {
            for (AloftParser.Component_tree_argContext arg : ct.component_tree_args().component_tree_arg()) {
                if (__.isset(arg.expression())) {
                    argVals.add(evalExpr(arg.expression(), env));
                } else if (__.isset(arg.html_element())) {
                    String raw = arg.html_element().getText();
                    argVals.add(new DomNodeRef(raw.startsWith("#") ? raw.substring(1) : raw));
                } else if (__.isset(arg.property())) {
                    Map<String, Object> named = new LinkedHashMap<>();
                    named.put(arg.property().property_name().getText(), evalPropValue(arg.property().property_value(), env));
                    argVals.add(named);
                }
            }
        }
        if (globalQueries.has(fnName)) {
            Object res = globalQueries.call(fnName, db, argVals.toArray());
            if (env.get("__uctx__") instanceof UpdateContext uctx) uctx.captureModelStatic(res);
            return res;
        }
        throw new IllegalArgumentException("Unknown server function or query '" + fnName + "'.");
    }

    @SuppressWarnings("unchecked")
    private Object invokeMethodOnReceiver(Object recv, String method, List<Object> args) {
        if (recv instanceof _AloftModel model) {
            return switch (method) {
                case "create" -> {
                    Map<String, Object> attrs = new LinkedHashMap<>();
                    for (Object a : args) {
                        if (a instanceof Map<?, ?> map) {
                            for (Map.Entry<?, ?> e : map.entrySet()) attrs.put(String.valueOf(e.getKey()), e.getValue());
                        }
                    }
                    yield model.create(attrs);
                }
                case "update" -> {
                    if (args.size() >= 2) {
                        Map<String, Object> attrs = new LinkedHashMap<>();
                        if (args.get(1) instanceof Map<?, ?> map) {
                            for (Map.Entry<?, ?> e : map.entrySet()) attrs.put(String.valueOf(e.getKey()), e.getValue());
                        }
                        yield model.update(args.get(0), attrs);
                    }
                    yield null;
                }
                case "find" -> args.isEmpty() ? null : model.find(args.get(0));
                case "all" -> model.all();
                case "count" -> model.count();
                case "exists" -> !args.isEmpty() && model.exists(args.get(0));
                default -> throw new IllegalArgumentException("Unsupported model method '" + method + "'.");
            };
        }
        if (recv instanceof AloftModelObject record) {
            return switch (method) {
                case "update" -> {
                    Map<String, Object> attrs = new LinkedHashMap<>();
                    for (Object a : args) {
                        if (a instanceof Map<?, ?> map) {
                            for (Map.Entry<?, ?> e : map.entrySet()) attrs.put(String.valueOf(e.getKey()), e.getValue());
                        }
                    }
                    yield record.update(attrs);
                }
                case "set" -> args.size() >= 2 ? record.set(String.valueOf(args.get(0)), args.get(1)) : record;
                case "save" -> record.save();
                case "delete" -> { record.delete(); yield Boolean.TRUE; }
                default -> null;
            };
        }
        if (recv instanceof UniversalInstance inst) {
            for (AloftFunctionContainer fn : inst.clazz.getFunctionContainers()) {
                if (method.equals(fn.getName())) {
                    return executeFunction(fn, args, inst);
                }
            }
            throw new IllegalArgumentException("Method '" + method + "' not found on class '" + inst.clazz.getName() + "'.");
        }
        if (recv instanceof AloftModuleClass modCls) {
            try {
                return modCls.invoke(method, args.toArray());
            } catch (Exception e) {
                throw new RuntimeException("Module class call failed: " + modCls.getName() + "." + method + "(): " + e.getMessage(), e);
            }
        }
        if (recv instanceof ClassAloftObject clazz) {
            AloftQuery set = clazz.buildQuerySet(register, db);
            if (set.has(method)) {
                return set.call(method, db, args.toArray());
            }
        }
        if (recv instanceof String s) {
            return switch (method) {
                case "trim" -> s.trim();
                case "toLowerCase" -> s.toLowerCase();
                case "toUpperCase" -> s.toUpperCase();
                case "includes", "contains" -> !args.isEmpty() && s.contains(String.valueOf(args.get(0)));
                case "startsWith" -> !args.isEmpty() && s.startsWith(String.valueOf(args.get(0)));
                case "endsWith" -> !args.isEmpty() && s.endsWith(String.valueOf(args.get(0)));
                default -> null;
            };
        }
        return null;
    }

    private Object evalPrimary(AloftParser.PrimaryContext p, Map<String, Object> env) {
        if (__.isset(p.expression())) return evalExpr(p.expression(), env);
        if (__.isset(p.literal())) return parseLiteral(p.literal());
        if (__.isset(p.html_element())) {
            String raw = p.html_element().getText();
            return new DomNodeRef(raw.startsWith("#") ? raw.substring(1) : raw);
        }
        if (__.isset(p.array())) return evalArray(p.array(), env);
        if (__.isset(p.var_name())) {
            String name = p.var_name().getText();
            if (env.containsKey(name)) return env.get(name);
            if (models.containsKey(name)) return models.get(name);
            if (register != null && register.hasClass(name)) return register.getClassObject(name);
            if (moduleRegistry != null) {
                var modCls = moduleRegistry.findClass(name);
                if (modCls.isPresent()) return modCls.get();
            }
            return null;
        }
        return null;
    }

    private Object readProperty(Object recv, String prop, Map<String, Object> env) {
        if (recv == null) return null;
        if (recv instanceof DomNodeRef domRef && env.get("__uctx__") instanceof UpdateContext uctx) {
            return uctx.getDomProp(domRef.id, prop);
        }
        if (recv instanceof UpdateContext uctx) {
            return uctx.state.get(prop);
        }
        if (recv instanceof AloftModelObject record) {
            return record.get(prop); // Allows server auth logic to read raw password while JSON output still hides it
        }
        if (recv instanceof Map<?, ?> m) {
            return m.get(prop);
        }
        if (recv instanceof UniversalInstance inst) {
            return inst.fields.get(prop);
        }
        if (recv instanceof String s && "length".equals(prop)) {
            return s.length();
        }
        if (recv instanceof List<?> l && "length".equals(prop)) {
            return l.size();
        }
        return null;
    }

    private Map<String, Object> evalObjectLiteral(AloftParser.Object_literalContext obj, Map<String, Object> env) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        for (AloftParser.Object_entryContext e : obj.object_entry()) {
            String k = unquote(__.isset(e.property_name()) ? e.property_name().getText() : e.string().getText());
            map.put(k, evalPropValue(e.property_value(), env));
        }
        return map;
    }

    private List<Object> evalArray(AloftParser.ArrayContext arr, Map<String, Object> env) {
        ArrayList<Object> list = new ArrayList<>();
        for (AloftParser.Property_valueContext pv : arr.property_value()) {
            list.add(evalPropValue(pv, env));
        }
        return list;
    }

    private Object evalPropValue(AloftParser.Property_valueContext pv, Map<String, Object> env) {
        if (__.isset(pv.expression())) return evalExpr(pv.expression(), env);
        if (__.isset(pv.object_literal())) return evalObjectLiteral(pv.object_literal(), env);
        if (__.isset(pv.array())) return evalArray(pv.array(), env);
        return unquote(pv.getText());
    }

    private static Object parseLiteral(AloftParser.LiteralContext lit) {
        if (__.isset(lit.NULL_VALUE())) return null;
        if (__.isset(lit.bool_literal())) return "true".equalsIgnoreCase(lit.bool_literal().getText());
        if (__.isset(lit.string())) return unquote(lit.string().getText());
        if (__.isset(lit.number())) {
            String txt = lit.number().getText();
            return txt.contains(".") ? Double.parseDouble(txt) : Integer.parseInt(txt);
        }
        return null;
    }

    private static boolean isTruthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.doubleValue() != 0;
        if (v instanceof String s) return !s.isEmpty();
        return true;
    }

    private static String unquote(String raw) {
        if (raw == null || raw.length() < 2) return raw == null ? "" : raw;
        if ((raw.startsWith("\"") && raw.endsWith("\"")) || (raw.startsWith("'") && raw.endsWith("'"))) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }

    /**
     * Serializes any server return value to JSON, automatically applying Laravel-style
     * {@code hidden} attribute filtering on {@link AloftModelObject} and {@link AloftModelCollection}.
     */
    public static String serializeToJson(Object val) {
        return AloftModelObject.valueToJson(sanitizeForJson(val));
    }

    private static Object sanitizeForJson(Object val) {
        if (val instanceof AloftModelObject rec) return rec.toMap();
        if (val instanceof AloftModelCollection col) return col.toMaps();
        if (val instanceof Map<?, ?> m) {
            LinkedHashMap<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                out.put(String.valueOf(e.getKey()), sanitizeForJson(e.getValue()));
            }
            return out;
        }
        if (val instanceof List<?> list) {
            ArrayList<Object> out = new ArrayList<>(list.size());
            for (Object item : list) out.add(sanitizeForJson(item));
            return out;
        }
        return val;
    }
}
