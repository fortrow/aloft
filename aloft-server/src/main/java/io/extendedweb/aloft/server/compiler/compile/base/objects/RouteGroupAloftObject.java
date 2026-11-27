package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.http.supporting.Route;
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
 * Compiled representation of a {@code ::routes} declaration.
 *
 * <p>Semantics:
 * <ul>
 *   <li>{@code ::routes default { ... }} defines base server routes with no URL prefix ({@code ""}).</li>
 *   <li>{@code ::routes api { ... }} or {@code ::routes api/v1 { ... }} prefixes every route in the
 *       group with {@code "/api"} or {@code "/api/v1"}.</li>
 *   <li>Optional {@code through mw1, mw2} attaches middleware names to every route in the group.</li>
 *   <li>Each {@code Target: /path} entry resolves {@code Target} against Pages, Models, or Callables
 *       imported/registered via top-level {@code source} imports.</li>
 * </ul>
 */
public class RouteGroupAloftObject extends AloftObject {

    public static final String DEFAULT_GROUP_NAME = "default";

    private boolean defaultGroup;
    private String prefix;
    private List<String> middlewareNames;
    protected ArrayList<Route> routes;
    private List<RouteBinding> bindings;

    public RouteGroupAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static RouteGroupAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.RoutesContext routesCtx = root.get(index).routes();
        if (!__.isset(routesCtx)) return null;
        return new RouteGroupAloftObject(routesCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() {
        return true;
    }

    @Override
    public String namedVar() {
        return "routes_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.routes = new ArrayList<>();
        this.bindings = new ArrayList<>();
        this.middlewareNames = new ArrayList<>();

        AloftParser.RoutesContext routesCtx = (AloftParser.RoutesContext) ctx;
        this.defaultGroup = __.isset(routesCtx.routes_name().DEFAULT_KEYWORD());
        this.prefix = this.defaultGroup ? "" : normalizePrefix(getName());

        if (__.isset(routesCtx.middleware_list())) {
            for (AloftParser.Var_nameContext mw : routesCtx.middleware_list().var_name()) {
                this.middlewareNames.add(mw.getText());
            }
        }

        parseProperties(syntax, register);
        register.registerRouteGroup(this, new ContextContainer(ctx, file));
        register.register(RouteGroupAloftObject.class, this, new ContextContainer(ctx, file));
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        Set<String> seenMethodPaths = new LinkedHashSet<>();

        for (AloftParser.SyntaxContext stmt : syntax) {
            if (__.isset(stmt.STATEMENT_END())) continue;
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) {
                new ContextContainer(stmt, file).e(
                        "Only 'Target: /path' route entries are allowed inside ::routes " + getName() + ".",
                        CompilerException.ExceptionType.CRITICAL
                );
                continue;
            }

            String targetName = pCtx.property_name().getText();
            AloftParser.Property_valueContext valCtx = pCtx.property_value();
            ContextContainer errCtx = new ContextContainer(pCtx, file);

            String rawPath = extractRoutePath(valCtx, errCtx);
            String fullPath = joinPrefixAndPath(this.prefix, rawPath);

            List<Route> built = resolveTargetRoutes(targetName, fullPath, register, errCtx);
            for (Route route : built) {
                String signature = route.getRequestTypeString() + " " + route.getPath().getPathString();
                if (!seenMethodPaths.add(signature)) {
                    errCtx.e(
                            "Duplicate route '" + signature + "' in ::routes " + getName() + ".",
                            CompilerException.ExceptionType.CRITICAL
                    );
                }
                this.routes.add(route);
            }
        }
    }

    private List<Route> resolveTargetRoutes(String targetName, String fullPath, CompiledObjectsRegister register, ContextContainer errCtx) throws CompilerException {
        // 1. Page target -> GET fullPath
        ArrayList<Object> pages = register.getList(PageAloftObject.class, targetName);
        if (!pages.isEmpty() && pages.get(0) instanceof PageAloftObject pageObj) {
            _AloftPage page = pageObj.getCompilerPage(fullPath);
            List<String> combinedMw = mergeMiddleware(this.middlewareNames, pageObj.getMiddlewareNames());
            Route route = new Route(fullPath, "GET", page)
                    .withMetadata(Route.RouteTargetType.PAGE, targetName, getName(), combinedMw);
            this.bindings.add(new RouteBinding(Route.RouteTargetType.PAGE, targetName, fullPath, List.of("GET"), combinedMw));
            return List.of(route);
        }

        // 2. ::callable block target -> declared HTTP method (default POST) fullPath
        CallableAloftObject callableObj = register.getCallable(targetName);
        if (callableObj == null) {
            ArrayList<Object> callables = register.getList(CallableAloftObject.class, targetName);
            if (!callables.isEmpty() && callables.get(0) instanceof CallableAloftObject c) {
                callableObj = c;
            }
        }
        if (callableObj != null) {
            List<String> combinedMw = mergeMiddleware(this.middlewareNames, callableObj.getMiddlewareNames());
            String method = callableObj.getHttpMethod();
            Route route = new Route(fullPath, method, callableObj)
                    .withMetadata(Route.RouteTargetType.CALLABLE, targetName, getName(), combinedMw);
            this.bindings.add(new RouteBinding(Route.RouteTargetType.CALLABLE, targetName, fullPath, List.of(method), combinedMw));
            return List.of(route);
        }

        // 3. Model target -> REST CRUD endpoints under fullPath and fullPath/:id
        ArrayList<Object> models = register.getList(ModelAloftObject.class, targetName);
        if (!models.isEmpty() && models.get(0) instanceof ModelAloftObject modelObj) {
            String itemPath = "/".equals(fullPath) ? "/:id" : fullPath + "/:id";
            List<Route> crud = List.of(
                    new Route(fullPath, "GET", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames),
                    new Route(fullPath, "POST", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames),
                    new Route(itemPath, "GET", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames),
                    new Route(itemPath, "PUT", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames),
                    new Route(itemPath, "PATCH", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames),
                    new Route(itemPath, "DELETE", modelObj).withMetadata(Route.RouteTargetType.MODEL, targetName, getName(), this.middlewareNames)
            );
            this.bindings.add(new RouteBinding(Route.RouteTargetType.MODEL, targetName, fullPath,
                    List.of("GET", "POST", "PUT", "PATCH", "DELETE"), this.middlewareNames));
            return crud;
        }

        errCtx.e(
                "Route group '" + getName() + "' references unknown Page, Model, or Callable '" + targetName + "'.",
                CompilerException.ExceptionType.CRITICAL
        );
        return Collections.emptyList();
    }

    public boolean isDefaultGroup() {
        return defaultGroup;
    }

    public String getPrefix() {
        return prefix;
    }

    public List<String> getMiddlewareNames() {
        return Collections.unmodifiableList(middlewareNames);
    }

    public ArrayList<Route> getRoutes() {
        return routes;
    }

    public List<RouteBinding> getBindings() {
        return Collections.unmodifiableList(bindings);
    }

    @Override
    public ArrayList<String> imports() { return null; }

    @Override
    public String extendsClassName() { return null; }

    @Override
    public String[] constructorArgs() { return new String[0]; }

    public static String getMethod() { return "routes"; }
    public static Class<?> getContextClass() { return AloftParser.RoutesContext.class; }
    public static Class<?> getObjectClass() { return null; }

    public record RouteBinding(
            Route.RouteTargetType targetType,
            String targetName,
            String fullPath,
            List<String> methods,
            List<String> middleware
    ) { }

    private static String extractRoutePath(AloftParser.Property_valueContext valCtx, ContextContainer errCtx) throws CompilerException {
        if (__.isset(valCtx.path())) {
            return valCtx.path().getText();
        }
        if (__.isset(valCtx.expression()) && valCtx.expression() instanceof AloftParser.PrimaryExprContext p
                && __.isset(p.primary().literal()) && __.isset(p.primary().literal().string())) {
            String raw = p.primary().literal().string().getText();
            String unquoted = raw.length() >= 2 ? raw.substring(1, raw.length() - 1) : raw;
            if (unquoted.startsWith("/")) return unquoted;
        }
        errCtx.e("Route value must be a valid URL path (e.g., / or /users/:id).", CompilerException.ExceptionType.CRITICAL);
        return "/";
    }

    private static String normalizePrefix(String groupName) {
        if (groupName == null || groupName.isBlank() || DEFAULT_GROUP_NAME.equals(groupName)) return "";
        String p = groupName.trim();
        if (!p.startsWith("/")) p = "/" + p;
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return "/".equals(p) ? "" : p;
    }

    private static String joinPrefixAndPath(String prefix, String routePath) {
        String p = (routePath == null || routePath.isBlank()) ? "/" : routePath.trim();
        if (!p.startsWith("/")) p = "/" + p;
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        if (prefix == null || prefix.isEmpty()) return p;
        if ("/".equals(p)) return prefix;
        return prefix + p;
    }

    private static List<String> mergeMiddleware(List<String> groupMw, List<String> targetMw) {
        Set<String> merged = new LinkedHashSet<>();
        if (groupMw != null) merged.addAll(groupMw);
        if (targetMw != null) merged.addAll(targetMw);
        return List.copyOf(merged);
    }

}
