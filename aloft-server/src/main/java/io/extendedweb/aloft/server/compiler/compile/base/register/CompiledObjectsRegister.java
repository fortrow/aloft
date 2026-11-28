package io.extendedweb.aloft.server.compiler.compile.base.register;

import io.extendedweb.aloft.lib._AloftObjects;
import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.http.middleware.types.HasHeaders;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.lang.types.base.A;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunction;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.objects.*;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftComponentClass;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftVariable;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;
import com.fortrow.jflux.todash.__;

import javax.management.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CompletionService;

public class CompiledObjectsRegister {

    private String childName = null;
    private HashMap<Class<?>, HashMap<String, CompiledObjectsRegister>> register = new HashMap<>();
    private ArrayList<Object> objects = new ArrayList<>();
    private ComponentObjectRegister components = null;
    private ProjectAloftObject project = null;
    private final java.util.LinkedHashMap<String, ProjectAloftObject> projectsByBuildType = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ProjectAloftObject> projectsByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, RouteGroupAloftObject> routeGroupsByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ThemeAloftObject> themesByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ElementAloftObject> elementsByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ComponentAloftObject> componentsByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, PageAloftObject> pagesByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ModelAloftObject> modelsByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, QueryAloftObject> queriesByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, ClassAloftObject> classesByName = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, CallableAloftObject> callablesByName = new java.util.LinkedHashMap<>();

    public CompiledObjectsRegister(String name) {
        this.childName = name;
    }

    public CompiledObjectsRegister(ComponentObjectRegister components) {
        this.components = components;
        this.components.registerBuiltin(this);
    }

    public ComponentObjectRegister getComponentsRegister() {
        return components;
    }

    public AloftComponentClass getComponent(String name) {
        return components.get(name);
    }

    public void register(Class<? extends AloftObject> parent, AloftObject instance, Object childInstance, ContextContainer ctx) throws CompilerException {
        HashMap<String, CompiledObjectsRegister> child = this.register.containsKey(parent) ? this.register.get(parent) : new HashMap<>();
        if(this.register.containsKey(parent)) {
            if(child.containsKey(instance.getName())) {
                CompiledObjectsRegister childRegister = child.get(instance.getName());
                this.register.get(parent).replace(instance.getName(), childRegister);
                childRegister.register(getExtendedInstanceType(instance), instance, childInstance, ctx);
                childRegister.appendObjects(childInstance);
            } else {
                CompiledObjectsRegister childRegister = new CompiledObjectsRegister(instance.getName());
                this.register.get(parent).put(instance.getName(), childRegister);
                childRegister.register(getExtendedInstanceType(instance), instance, childInstance, ctx, true);
                childRegister.appendObjects(childInstance);
            }
        } else {
            CompiledObjectsRegister childRegister = new CompiledObjectsRegister(instance.getName());
            this.register.put(parent, new HashMap<>());
            this.register.get(parent).put(instance.getName(), childRegister);
            childRegister.register(getExtendedInstanceType(instance), instance, childInstance, ctx, true);
            childRegister.appendObjects(childInstance);
        }
    }

    public void register(Class<? extends AloftObject> parent, AloftObject instance, ContextContainer ctx) throws CompilerException {
            HashMap<String, CompiledObjectsRegister> child = this.register.containsKey(parent) ? this.register.get(parent) : new HashMap<>();
            if(child.containsKey(instance.getName())) {
                CompiledObjectsRegister childRegister = child.get(instance.getName());
                childRegister.register(getExtendedInstanceType(instance), instance, ctx);
                childRegister.appendObjects(instance);
                this.register.get(parent).replace(instance.getName(), childRegister);
            } else {
                CompiledObjectsRegister childRegister = new CompiledObjectsRegister(instance.getName());
                if(!this.register.containsKey(parent)) { this.register.put(parent, new HashMap<>()); }
                this.register.get(parent).put(instance.getName(), childRegister);
                childRegister.register(getExtendedInstanceType(instance), instance, ctx, true);
                childRegister.appendObjects(instance);
            }
//        } else {
//            CompiledObjectsRegister childRegister = new CompiledObjectsRegister(instance.getName());
//            this.register.put(parent, new HashMap<>());
//            this.register.get(parent).put(instance.getName(), childRegister);
//            childRegister.register(getExtendedInstanceType(instance), instance, ctx, true);
//            childRegister.appendObjects(instance);
//        }
    }

    public void register(Class<? extends AloftObject> parent, AloftObject instance, Object childInstance, ContextContainer ctx, boolean init) throws CompilerException {
        HashMap<String, CompiledObjectsRegister> child = this.register.containsKey(parent) ? this.register.get(parent) : new HashMap<>();
        if(this.register.containsKey(parent)) {
            if(child.containsKey(instance.getName())) {
                CompiledObjectsRegister childRegister = child.get(instance.getName());
                childRegister.register(getExtendedInstanceType(instance), instance, childInstance, ctx, false);
                childRegister.appendObjects(childInstance);
                this.register.get(parent).replace(instance.getName(), childRegister);
            }
        }
    }

    public void register(Class<? extends AloftObject> parent, AloftObject instance, ContextContainer ctx, boolean init) throws CompilerException {
        HashMap<String, CompiledObjectsRegister> child = this.register.containsKey(parent) ? this.register.get(parent) : new HashMap<>();
        if(this.register.containsKey(parent)) {
            if(child.containsKey(instance.getName())) {
                CompiledObjectsRegister childRegister = child.get(instance.getName());
                childRegister.register(getExtendedInstanceType(instance), instance, ctx);
                childRegister.appendObjects(instance);
                this.register.get(parent).replace(instance.getName(), childRegister);
            }
        }
    }

    public void appendObjects(Object o) {
        this.objects.add(o);
    }

    public CompiledObjectsRegister getChildRegister(Class<?> parent, String identifier) {
        return register.get(parent).get(identifier);
    }

    public ArrayList<AloftVariable> getVars(Class<?> parent, String identifier) {
        CompiledObjectsRegister register = this.register.get(parent).get(identifier);
        ArrayList<AloftVariable> list = new ArrayList<>();
        ArrayList<Object> all = register.getObjects();
        for(Object o : all) {
            Class<?> c = getObjectInstanceType(o);
            if(c.equals(AloftVariable.class)) list.add(((AloftVariable) o));
        }
        return list;
    }

    public ArrayList<AloftVariable> getVars() {
        ArrayList<AloftVariable> list = new ArrayList<>();
        ArrayList<Object> all = getObjects();
        for(Object o : all) {
            Class<?> c = getObjectInstanceType(o);
            if(c.equals(AloftVariable.class)) list.add(((AloftVariable) o));
        }
        return list;
    }

    public ArrayList<Object> getObjects() {
        return objects;
    }

    private static Class<? extends AloftObject> getExtendedInstanceType(AloftObject object) {
        if(object instanceof PageAloftObject) return PageAloftObject.class;
        if(object instanceof ComponentAloftObject) return ComponentAloftObject.class;
        if(object instanceof ElementAloftObject) return ElementAloftObject.class;
        if(object instanceof ThemeAloftObject) return ThemeAloftObject.class;
        if(object instanceof ProjectAloftObject) return ProjectAloftObject.class;
        if(object instanceof QueryAloftObject) return QueryAloftObject.class;
        if(object instanceof ModelAloftObject) return ModelAloftObject.class;
        if(object instanceof RouteGroupAloftObject) return RouteGroupAloftObject.class;
        if(object instanceof CallableAloftObject) return CallableAloftObject.class;
        if(object instanceof ClassAloftObject) return ClassAloftObject.class;
        return null;
    }

    private static Class<?> getObjectInstanceType(Object object) {
        if(object instanceof PageAloftObject) return PageAloftObject.class;
        if(object instanceof ComponentAloftObject) return ComponentAloftObject.class;
        if(object instanceof ElementAloftObject) return ElementAloftObject.class;
        if(object instanceof ThemeAloftObject) return ThemeAloftObject.class;
        if(object instanceof ProjectAloftObject) return ProjectAloftObject.class;
        if(object instanceof QueryAloftObject) return QueryAloftObject.class;
        if(object instanceof ModelAloftObject) return ModelAloftObject.class;
        if(object instanceof RouteGroupAloftObject) return RouteGroupAloftObject.class;
        if(object instanceof CallableAloftObject) return CallableAloftObject.class;
        if(object instanceof ClassAloftObject) return ClassAloftObject.class;
        if(object instanceof AloftFunctionContainer) return AloftFunctionContainer.class;
        if(object instanceof AloftVariable) return AloftVariable.class;
        return null;
    }

    private String getIdentifier(Object object) {
        if(object instanceof PageAloftObject) return ((PageAloftObject) object).getName();
        if(object instanceof ComponentAloftObject) return ((ComponentAloftObject) object).getName();
        if(object instanceof ElementAloftObject) return ((ElementAloftObject) object).getName();
        if(object instanceof ThemeAloftObject) return ((ThemeAloftObject) object).getName();
        if(object instanceof ProjectAloftObject) return ((ProjectAloftObject) object).getName();
        if(object instanceof QueryAloftObject) return ((QueryAloftObject) object).getName();
        if(object instanceof ModelAloftObject) return ((ModelAloftObject) object).getName();
        if(object instanceof RouteGroupAloftObject) return ((RouteGroupAloftObject) object).getName();
        if(object instanceof CallableAloftObject) return ((CallableAloftObject) object).getName();
        if(object instanceof ClassAloftObject) return ((ClassAloftObject) object).getName();
        if(object instanceof AloftFunctionContainer) return ((AloftFunctionContainer) object).getName();
        if(object instanceof AloftVariable) return ((AloftVariable) object).getIdentifier();
        return null;
    }

    public boolean exists(HashMap<String, CompiledObjectsRegister> register, String identifier) {
        if(register.isEmpty() || !register.containsKey(identifier)) return false;
        return true;
    }

    public Object get(Class<?> parent, String parentName, String childName) {
        if(!register.containsKey(parent)) return null;
        HashMap<String, CompiledObjectsRegister> map = register.get(parent);
        if(!exists(map, parentName)) return null;
        CompiledObjectsRegister objects = map.get(parentName);
        ArrayList<Object> list = objects.getObjects();
        for(Object o : list) {
            String identifier = getIdentifier(o);
            if(__.same(childName, identifier)) return o;
        }
        return null;
    }

    public ArrayList<Object> getList(Class<?> parent, String identifier) {
        if(!register.containsKey(parent)) return new ArrayList<>();
        HashMap<String, CompiledObjectsRegister> map = register.get(parent);
        if(!exists(map, identifier)) return new ArrayList<>();
        return map.get(identifier).getObjects();
    }

    public void registerProject(ProjectAloftObject projectObject, ContextContainer ctx) throws CompilerException {
        if (projectObject == null) return;
        String buildTypeKey = projectObject.getNormalizedBuildType();
        ProjectAloftObject existingForType = projectsByBuildType.get(buildTypeKey);
        if (existingForType != null && existingForType != projectObject) {
            ctx.e("Duplicate ::project declaration '" + projectObject.getName()
                    + "' for build type '" + buildTypeKey + "'; project '"
                    + existingForType.getName() + "' is already defined for this build type.",
                    CompilerException.ExceptionType.FATAL);
            return;
        }
        projectsByBuildType.put(buildTypeKey, projectObject);
        projectsByName.put(projectObject.getName(), projectObject);
        if (this.project == null || "default".equals(buildTypeKey)) {
            this.project = projectObject;
        }
    }

    public ProjectAloftObject getProject() {
        if (this.project != null) return this.project;
        if (projectsByBuildType.containsKey("default")) return projectsByBuildType.get("default");
        return projectsByBuildType.isEmpty() ? null : projectsByBuildType.values().iterator().next();
    }

    /**
     * Resolves the {@code ::project} declaration targeting {@code buildType}
     * ({@code web}, {@code backend}, {@code desktop}, {@code android}, {@code ios}, {@code mobile}),
     * falling back cleanly to {@code default} or the primary project.
     */
    public ProjectAloftObject getProjectForTarget(String buildType) {
        if (buildType == null || buildType.isBlank()) return getProject();
        String key = buildType.trim().toLowerCase(java.util.Locale.ROOT);
        if (projectsByBuildType.containsKey(key)) return projectsByBuildType.get(key);
        if (("android".equals(key) || "ios".equals(key)) && projectsByBuildType.containsKey("mobile")) {
            return projectsByBuildType.get("mobile");
        }
        if ("backend".equals(key) && projectsByBuildType.containsKey("web")) {
            return projectsByBuildType.get("web");
        }
        if ("web".equals(key) && projectsByBuildType.containsKey("backend")) {
            return projectsByBuildType.get("backend");
        }
        if (projectsByBuildType.containsKey("default")) return projectsByBuildType.get("default");
        return getProject();
    }

    public java.util.Map<String, ProjectAloftObject> getProjectsByBuildType() {
        return java.util.Collections.unmodifiableMap(projectsByBuildType);
    }

    public java.util.Collection<ProjectAloftObject> getAllProjects() {
        return java.util.Collections.unmodifiableCollection(projectsByName.values());
    }

    public void registerRouteGroup(RouteGroupAloftObject group, ContextContainer ctx) throws CompilerException {
        if (group == null) return;
        String key = group.getName();
        if (routeGroupsByName.containsKey(key) && routeGroupsByName.get(key) != group) {
            ctx.e("Duplicate ::routes declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        routeGroupsByName.put(key, group);
    }

    public boolean hasRouteGroup(String name) {
        return name != null && routeGroupsByName.containsKey(name);
    }

    public RouteGroupAloftObject getRouteGroup(String name) {
        return name == null ? null : routeGroupsByName.get(name);
    }

    public java.util.Collection<RouteGroupAloftObject> getAllRouteGroups() {
        return java.util.Collections.unmodifiableCollection(routeGroupsByName.values());
    }

    public void registerTheme(ThemeAloftObject theme, ContextContainer ctx) throws CompilerException {
        if (theme == null) return;
        String key = theme.getName();
        if (themesByName.containsKey(key) && themesByName.get(key) != theme) {
            ctx.e("Duplicate theme declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        themesByName.put(key, theme);
    }

    public boolean hasTheme(String name) { return name != null && themesByName.containsKey(name); }
    public ThemeAloftObject getTheme(String name) { return name == null ? null : themesByName.get(name); }
    public java.util.Collection<ThemeAloftObject> getAllThemes() { return java.util.Collections.unmodifiableCollection(themesByName.values()); }

    public void registerElement(ElementAloftObject element, ContextContainer ctx) throws CompilerException {
        if (element == null) return;
        String key = element.getName();
        if (elementsByName.containsKey(key) && elementsByName.get(key) != element) {
            ctx.e("Duplicate element declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        elementsByName.put(key, element);
    }

    public boolean hasElement(String name) { return name != null && elementsByName.containsKey(name); }
    public ElementAloftObject getElement(String name) { return name == null ? null : elementsByName.get(name); }
    public java.util.Collection<ElementAloftObject> getAllElements() { return java.util.Collections.unmodifiableCollection(elementsByName.values()); }

    public void registerComponent(ComponentAloftObject component, ContextContainer ctx) throws CompilerException {
        if (component == null) return;
        String key = component.getName();
        if (componentsByName.containsKey(key) && componentsByName.get(key) != component) {
            ctx.e("Duplicate component declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        componentsByName.put(key, component);
    }

    public boolean hasComponent(String name) { return name != null && componentsByName.containsKey(name); }
    public ComponentAloftObject getComponentObject(String name) { return name == null ? null : componentsByName.get(name); }
    public java.util.Collection<ComponentAloftObject> getAllComponents() { return java.util.Collections.unmodifiableCollection(componentsByName.values()); }

    public void registerPage(PageAloftObject page, ContextContainer ctx) throws CompilerException {
        if (page == null) return;
        String key = page.getName();
        if (pagesByName.containsKey(key) && pagesByName.get(key) != page) {
            ctx.e("Duplicate ::page declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        pagesByName.put(key, page);
    }

    public boolean hasPage(String name) { return name != null && pagesByName.containsKey(name); }
    public PageAloftObject getPage(String name) { return name == null ? null : pagesByName.get(name); }
    public java.util.Collection<PageAloftObject> getAllPages() { return java.util.Collections.unmodifiableCollection(pagesByName.values()); }

    public void registerModel(ModelAloftObject model, ContextContainer ctx) throws CompilerException {
        if (model == null) return;
        String key = model.modelName();
        if (modelsByName.containsKey(key) && modelsByName.get(key) != model) {
            ctx.e("Duplicate model declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        modelsByName.put(key, model);
    }

    public boolean hasModel(String name) { return name != null && modelsByName.containsKey(name); }
    public ModelAloftObject getModel(String name) { return name == null ? null : modelsByName.get(name); }
    public java.util.Collection<ModelAloftObject> getAllModels() { return java.util.Collections.unmodifiableCollection(modelsByName.values()); }

    public void registerQuery(QueryAloftObject query, ContextContainer ctx) throws CompilerException {
        if (query == null) return;
        String key = query.getQueryName();
        if (key == null || key.isBlank()) return;
        if (queriesByName.containsKey(key) && queriesByName.get(key) != query) {
            ctx.e("Duplicate query declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        queriesByName.put(key, query);
    }

    public boolean hasQuery(String name) { return name != null && queriesByName.containsKey(name); }
    public QueryAloftObject getQuery(String name) { return name == null ? null : queriesByName.get(name); }
    public java.util.Collection<QueryAloftObject> getAllQueries() { return java.util.Collections.unmodifiableCollection(queriesByName.values()); }

    public io.extendedweb.aloft.lib.lang.structure.AloftQuery buildQueryRegistry(com.fortrow.jflux.db.Db db) {
        io.extendedweb.aloft.lib.lang.structure.AloftQuery registry = new io.extendedweb.aloft.lib.lang.structure.AloftQuery("global", db);
        for (QueryAloftObject q : queriesByName.values()) {
            if (q.getQueryName() != null && !q.getQueryName().isBlank()) {
                registry.register(q.getQueryName(), q.buildQuery(this, db));
            }
        }
        return registry;
    }

    public void registerClass(ClassAloftObject clazz, ContextContainer ctx) throws CompilerException {
        if (clazz == null) return;
        String key = clazz.getName();
        if (key == null || key.isBlank()) return;
        if (classesByName.containsKey(key) && classesByName.get(key) != clazz) {
            ctx.e("Duplicate class declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        classesByName.put(key, clazz);
    }

    public boolean hasClass(String name) { return name != null && classesByName.containsKey(name); }
    public ClassAloftObject getClassObject(String name) { return name == null ? null : classesByName.get(name); }
    public java.util.Collection<ClassAloftObject> getAllClasses() { return java.util.Collections.unmodifiableCollection(classesByName.values()); }

    public void registerCallable(CallableAloftObject callable, ContextContainer ctx) throws CompilerException {
        if (callable == null) return;
        String key = callable.getName();
        if (key == null || key.isBlank()) return;
        if (callablesByName.containsKey(key) && callablesByName.get(key) != callable) {
            ctx.e("Duplicate ::callable declaration '" + key + "'.", CompilerException.ExceptionType.CRITICAL);
        }
        callablesByName.put(key, callable);
    }

    public boolean hasCallable(String name) { return name != null && callablesByName.containsKey(name); }
    public CallableAloftObject getCallable(String name) { return name == null ? null : callablesByName.get(name); }
    public java.util.Collection<CallableAloftObject> getAllCallables() { return java.util.Collections.unmodifiableCollection(callablesByName.values()); }

    /**
     * Automatically determines which universal {@code class} declarations are needed on the
     * frontend (either referenced by any compiled component, page, or element, or directly
     * using DOM/frontend features) and returns them ordered parents-before-subclasses so the
     * server can serve them as JavaScript.
     */
    public java.util.List<ClassAloftObject> getFrontendClasses() {
        java.util.LinkedHashSet<String> neededNames = new java.util.LinkedHashSet<>();

        // 1. Collect identifiers referenced by frontend UI objects (components, pages, elements)
        //    Note: back-end update functions & server callables run on the server, while front-end
        //    update functions and component trees run on the client.
        java.util.LinkedHashSet<String> uiIdentifiers = new java.util.LinkedHashSet<>();
        for (ComponentAloftObject c : componentsByName.values()) collectIdentifiers(c.getParserContext(), uiIdentifiers);
        for (PageAloftObject p : pagesByName.values()) collectIdentifiers(p.getParserContext(), uiIdentifiers);
        for (ElementAloftObject e : elementsByName.values()) collectIdentifiers(e.getParserContext(), uiIdentifiers);

        for (ClassAloftObject clazz : classesByName.values()) {
            if (!clazz.isFrontendEligible()) continue;
            if (clazz.usesFrontendFeatures() || uiIdentifiers.contains(clazz.getName())) {
                neededNames.add(clazz.getName());
            }
        }

        // 2. Transitively include referenced parent/helper universal classes
        java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>(neededNames);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            ClassAloftObject clazz = classesByName.get(cur);
            if (clazz == null) continue;
            if (clazz.getParentClassName() != null && classesByName.containsKey(clazz.getParentClassName())) {
                ClassAloftObject parent = classesByName.get(clazz.getParentClassName());
                if (parent.isFrontendEligible() && neededNames.add(parent.getName())) {
                    queue.add(parent.getName());
                }
            }
            for (String ref : clazz.getReferencedIdentifiers()) {
                ClassAloftObject dep = classesByName.get(ref);
                if (dep != null && dep.isFrontendEligible() && neededNames.add(dep.getName())) {
                    queue.add(dep.getName());
                }
            }
        }

        // 3. Topologically sort so parent classes are emitted before subclasses
        java.util.ArrayList<ClassAloftObject> ordered = new java.util.ArrayList<>();
        java.util.HashSet<String> visited = new java.util.HashSet<>();
        for (String name : neededNames) {
            visitClassOrder(name, neededNames, visited, ordered);
        }
        return java.util.Collections.unmodifiableList(ordered);
    }

    private void visitClassOrder(String name, java.util.Set<String> needed, java.util.Set<String> visited, java.util.List<ClassAloftObject> ordered) {
        if (!visited.add(name)) return;
        ClassAloftObject clazz = classesByName.get(name);
        if (clazz == null) return;
        String parent = clazz.getParentClassName();
        if (parent != null && needed.contains(parent)) {
            visitClassOrder(parent, needed, visited, ordered);
        }
        ordered.add(clazz);
    }

    private static void collectIdentifiers(org.antlr.v4.runtime.tree.ParseTree node, java.util.Set<String> out) {
        if (node == null) return;
        if (node instanceof AloftParser.Var_nameContext vn) {
            out.add(vn.getText());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectIdentifiers(node.getChild(i), out);
        }
    }

    /**
     * Builds the JavaScript bundle for all universal classes needed on the frontend.
     * Returns an empty string if no classes are needed on the frontend.
     */
    public String buildFrontendClassesJs() {
        java.util.List<ClassAloftObject> frontendClasses = getFrontendClasses();
        if (frontendClasses.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("// Auto-generated by Aloft: universal classes served to frontend\n");
        for (ClassAloftObject clazz : frontendClasses) {
            sb.append(clazz.toJavaScript()).append("\n");
        }
        return sb.toString();
    }

    /**
     * Compiles all component & page {@code update} and {@code slot} functions into a live
     * client-side reactive runtime bundle ({@code /__aloft/updates.js}) wired to DOM bindings
     * ({@code data-aloft-click}, {@code data-aloft-input}, {@code data-aloft-change},
     * {@code data-aloft-bind}) and server {@code CallableClassName::callable} RPC endpoints.
     */
    public String buildUpdatesJs() {
        java.util.Set<String> callableClasses = new java.util.LinkedHashSet<>(callablesByName.keySet());

        java.util.ArrayList<String> updateDefs = new java.util.ArrayList<>();
        java.util.ArrayList<String> staticListenerDefs = new java.util.ArrayList<>();
        java.util.LinkedHashSet<String> staticVarNames = new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<String> staticUpdateKeys = new java.util.LinkedHashSet<>();
        java.util.LinkedHashMap<String, java.util.List<String>> modelStaticFields = new java.util.LinkedHashMap<>();

        for (ModelAloftObject model : modelsByName.values()) {
            java.util.List<String> sf = model.getStaticFieldNames();
            if (!sf.isEmpty()) {
                modelStaticFields.put(model.modelName(), sf);
                for (String f : sf) {
                    staticVarNames.add(model.modelName() + "." + f);
                    staticVarNames.add(f);
                }
            }
        }
        for (ComponentAloftObject comp : componentsByName.values()) {
            for (AloftVariable v : comp.getDeclaredVariables()) {
                if (v.isStatic()) staticVarNames.add(v.getIdentifier());
            }
            for (AloftFunctionContainer fn : comp.getUpdateFunctions()) {
                if (fn.isStaticUpdate()) staticUpdateKeys.add(comp.getName() + "." + fn.getName());
            }
            appendUpdateFunctions(comp.getName(), comp.getUpdateFunctions(), comp.getSlotFunctions(), comp.getCallableFunctions(), callableClasses, updateDefs);
            appendStaticListeners(comp.getStaticListeners(), comp.getCallableFunctions(), comp.getName(), callableClasses, staticListenerDefs);
        }
        for (PageAloftObject page : pagesByName.values()) {
            for (AloftVariable v : page.getDeclaredVariables()) {
                if (v.isStatic()) staticVarNames.add(v.getIdentifier());
            }
            for (AloftFunctionContainer fn : page.getUpdateFunctions()) {
                if (fn.isStaticUpdate()) staticUpdateKeys.add(page.getName() + "." + fn.getName());
            }
            appendUpdateFunctions(page.getName(), page.getUpdateFunctions(), page.getSlotFunctions(), page.getCallableFunctions(), callableClasses, updateDefs);
            appendStaticListeners(page.getStaticListeners(), page.getCallableFunctions(), page.getName(), callableClasses, staticListenerDefs);
        }

        StringBuilder staticSchemaJson = new StringBuilder();
        staticSchemaJson.append("{\"models\":{");
        boolean firstM = true;
        for (java.util.Map.Entry<String, java.util.List<String>> e : modelStaticFields.entrySet()) {
            if (!firstM) staticSchemaJson.append(",");
            firstM = false;
            staticSchemaJson.append("\"").append(e.getKey()).append("\":[");
            for (int i = 0; i < e.getValue().size(); i++) {
                if (i > 0) staticSchemaJson.append(",");
                staticSchemaJson.append("\"").append(e.getValue().get(i)).append("\"");
            }
            staticSchemaJson.append("]");
        }
        staticSchemaJson.append("},\"vars\":[");
        int vi = 0;
        for (String sv : staticVarNames) {
            if (vi++ > 0) staticSchemaJson.append(",");
            staticSchemaJson.append("\"").append(sv).append("\"");
        }
        staticSchemaJson.append("],\"updates\":[");
        int ui = 0;
        for (String su : staticUpdateKeys) {
            if (ui++ > 0) staticSchemaJson.append(",");
            staticSchemaJson.append("\"").append(su).append("\"");
        }
        staticSchemaJson.append("]}");

        StringBuilder sb = new StringBuilder();
        sb.append("// Auto-generated by Aloft: reactive update runtime & RPC bridge (unified with Aloft.store & Aloft.router)\n");
        sb.append("(function(){\n");
        sb.append("  window.Aloft = window.Aloft || {};\n");
        sb.append("  function resolveDomEl(t){ if (!t) return null; if (typeof t !== 'string') return t; return t.startsWith('#') || t.startsWith('.') || t.startsWith('[') ? document.querySelector(t) : document.getElementById(t); }\n");
        sb.append("  window.Aloft.unmount = window.Aloft.unmount || function(target){ const el = resolveDomEl(target || '#aloft-app'); if (el) el.innerHTML = ''; };\n");
        sb.append("  window.Aloft.setSlot = window.Aloft.setSlot || async function(name, content){\n");
        sb.append("    const slot = document.querySelector('[data-aloft-slot=\"' + name + '\"]') || document.getElementById('slot-' + name);\n");
        sb.append("    if (!slot) return;\n");
        sb.append("    if (typeof content === 'string' && /^[A-Z][A-Za-z0-9_]*$/.test(content) && typeof window.Aloft.mount === 'function') {\n");
        sb.append("      await window.Aloft.mount('[data-aloft-slot=\"' + name + '\"]', content);\n");
        sb.append("    } else { slot.textContent = content == null ? '' : String(content); }\n");
        sb.append("  };\n");
        sb.append("  window.Aloft.clearSlot = window.Aloft.clearSlot || function(name){\n");
        sb.append("    const slot = document.querySelector('[data-aloft-slot=\"' + name + '\"]') || document.getElementById('slot-' + name);\n");
        sb.append("    if (slot) slot.innerHTML = '';\n");
        sb.append("  };\n");
        sb.append("  window.Aloft.ui = Object.assign(window.Aloft.ui || {}, {\n");
        sb.append("    show(t){ const e = resolveDomEl(t); if (e){ e.hidden = false; e.classList.remove('hidden'); if (e.style.display === 'none') e.style.display = ''; } },\n");
        sb.append("    hide(t){ const e = resolveDomEl(t); if (e){ e.hidden = true; e.classList.add('hidden'); } },\n");
        sb.append("    toggle(t){ const e = resolveDomEl(t); if (e){ const h = e.hidden || e.classList.contains('hidden'); if (h) window.Aloft.ui.show(e); else window.Aloft.ui.hide(e); } },\n");
        sb.append("    focus(t){ const e = resolveDomEl(t); if (e && e.focus) e.focus(); },\n");
        sb.append("    scrollTo(t){ const e = resolveDomEl(t); if (e && e.scrollIntoView) e.scrollIntoView({ behavior: 'smooth' }); },\n");
        sb.append("    setAttr(t, k, v){ const e = resolveDomEl(t); if (e) e.setAttribute(String(k), String(v ?? '')); },\n");
        sb.append("    addClass(t, c){ const e = resolveDomEl(t); if (e) e.classList.add(...String(c).split(/\\s+/).filter(Boolean)); },\n");
        sb.append("    removeClass(t, c){ const e = resolveDomEl(t); if (e) e.classList.remove(...String(c).split(/\\s+/).filter(Boolean)); },\n");
        sb.append("    toast(msg, variant){ console.info('[Aloft Toast:' + (variant || 'info') + ']', msg); },\n");
        sb.append("    notify(title, msg, variant){ console.info('[Aloft Notify:' + (variant || 'info') + ']', title, msg); }\n");
        sb.append("  });\n");
        sb.append("  window.Aloft.fn = Object.assign(window.Aloft.fn || {}, {\n");
        sb.append("    len(v){ if (v == null) return 0; if (typeof v === 'string' || Array.isArray(v)) return v.length; if (typeof v === 'object') return Object.keys(v).length; return String(v).length; },\n");
        sb.append("    str(v){ return v == null ? '' : String(v); },\n");
        sb.append("    trim(s){ return String(s ?? '').trim(); },\n");
        sb.append("    lower(s){ return String(s ?? '').toLowerCase(); },\n");
        sb.append("    upper(s){ return String(s ?? '').toUpperCase(); },\n");
        sb.append("    replace(s, a, b){ return String(s ?? '').split(String(a)).join(String(b)); },\n");
        sb.append("    split(s, d){ return String(s ?? '').split(String(d ?? '')); },\n");
        sb.append("    join(a, d){ return Array.isArray(a) ? a.join(String(d ?? '')) : String(a ?? ''); },\n");
        sb.append("    startsWith(s, p){ return String(s ?? '').startsWith(String(p ?? '')); },\n");
        sb.append("    endsWith(s, p){ return String(s ?? '').endsWith(String(p ?? '')); },\n");
        sb.append("    contains(h, n){ if (Array.isArray(h)) return h.includes(n); return String(h ?? '').includes(String(n ?? '')); },\n");
        sb.append("    substr(s, st, l){ const t = String(s ?? ''); return l === undefined ? t.slice(st) : t.slice(st, st + l); },\n");
        sb.append("    indexOf(s, sub){ return String(s ?? '').indexOf(String(sub ?? '')); },\n");
        sb.append("    toFixed(v, d){ return Number(v || 0).toFixed(Math.max(0, Math.min(20, Number(d || 0)))); },\n");
        sb.append("    push(a, x){ const out = Array.isArray(a) ? a.slice() : []; out.push(x); return out; },\n");
        sb.append("    pop(a){ return Array.isArray(a) && a.length ? a[a.length - 1] : null; },\n");
        sb.append("    slice(a, s, e){ return Array.isArray(a) ? a.slice(s, e) : []; },\n");
        sb.append("    keys(o){ return o && typeof o === 'object' ? Object.keys(o) : []; },\n");
        sb.append("    values(o){ return o && typeof o === 'object' ? Object.values(o) : []; },\n");
        sb.append("    merge(a, b){ return Object.assign({}, a || {}, b || {}); },\n");
        sb.append("    range(s, e){ const o = []; for (let i = Number(s); i < Number(e) && o.length < 100000; i++) o.push(i); return o; },\n");
        sb.append("    reverse(a){ return Array.isArray(a) ? a.slice().reverse() : []; },\n");
        sb.append("    sort(a){ return Array.isArray(a) ? a.slice().sort((x, y) => typeof x === 'number' && typeof y === 'number' ? x - y : String(x).localeCompare(String(y))) : []; },\n");
        sb.append("    jsonEncode(v){ return JSON.stringify(v); },\n");
        sb.append("    jsonDecode(s){ try { return JSON.parse(String(s)); } catch { return null; } },\n");
        sb.append("    now(){ return Date.now(); },\n");
        sb.append("    isoNow(){ return new Date().toISOString(); },\n");
        sb.append("    log(v){ console.log('[Aloft]', v); return v; },\n");
        sb.append("    print(v){ console.log('[Aloft]', v); return v; }\n");
        sb.append("  });\n");
        sb.append("  window.__aloftStatic = ").append(staticSchemaJson).append(";\n");
        sb.append("  if (window.Aloft && window.Aloft.store && typeof window.Aloft.store.registerStaticSchema === 'function') {\n");
        sb.append("    window.Aloft.store.registerStaticSchema(window.__aloftStatic);\n");
        sb.append("  }\n");
        sb.append("  const fallbackState = {};\n");
        sb.append("  function getStore(){ return window.Aloft && window.Aloft.store ? window.Aloft.store : null; }\n");
        sb.append("  function syncBindings(prop, val){\n");
        sb.append("    document.querySelectorAll('[data-aloft-bind=\"' + prop + '\"],[data-aloft-static=\"' + prop + '\"]').forEach(function(el){\n");
        sb.append("      if (val === null || val === undefined || val === '') {\n");
        sb.append("        el.textContent = '';\n");
        sb.append("      } else {\n");
        sb.append("        if (el.style && el.style.display === 'none') el.style.display = '';\n");
        sb.append("        el.textContent = String(val);\n");
        sb.append("      }\n");
        sb.append("    });\n");
        sb.append("    document.querySelectorAll('[data-aloft-model=\"' + prop + '\"]').forEach(function(el){\n");
        sb.append("      if (el.value !== String(val ?? '')) el.value = String(val ?? '');\n");
        sb.append("    });\n");
        sb.append("  }\n");
        sb.append("  const stateProxy = new Proxy(fallbackState, {\n");
        sb.append("    get(target, prop){\n");
        sb.append("      const s = getStore();\n");
        sb.append("      if (s && s.state[prop] !== undefined) return s.state[prop];\n");
        sb.append("      return target[prop];\n");
        sb.append("    },\n");
        sb.append("    set(target, prop, value){\n");
        sb.append("      target[prop] = value;\n");
        sb.append("      const s = getStore();\n");
        sb.append("      if (s) s.commit(String(prop), value);\n");
        sb.append("      else syncBindings(String(prop), value);\n");
        sb.append("      return true;\n");
        sb.append("    }\n");
        sb.append("  });\n");
        sb.append("  const aloft = {\n");
        sb.append("    state: stateProxy,\n");
        sb.append("    updates: {},\n");
        sb.append("    async applyUpdateResult(res){\n");
        sb.append("      if (!res || typeof res !== 'object') return;\n");
        sb.append("      const st = getStore();\n");
        sb.append("      if (res.clearSession === true && st && typeof st.clearSession === 'function') st.clearSession();\n");
        sb.append("      if (st && typeof st.applyStaticPayload === 'function') st.applyStaticPayload(res);\n");
        sb.append("      if (res.state && typeof res.state === 'object') {\n");
        sb.append("        Object.keys(res.state).forEach(function(k){ stateProxy[k] = res.state[k]; });\n");
        sb.append("      }\n");
        sb.append("      if (res.dom && typeof res.dom === 'object') {\n");
        sb.append("        Object.keys(res.dom).forEach(function(id){\n");
        sb.append("          const el = document.getElementById(id);\n");
        sb.append("          if (!el) return;\n");
        sb.append("          const patch = res.dom[id];\n");
        sb.append("          Object.keys(patch).forEach(function(prop){\n");
        sb.append("            if (prop === 'className') el.className = patch[prop];\n");
        sb.append("            else if (prop === 'value') el.value = patch[prop];\n");
        sb.append("            else if (prop === 'textContent') el.textContent = patch[prop];\n");
        sb.append("            else if (prop === 'display') el.style.display = patch[prop];\n");
        sb.append("            else el.setAttribute(prop, patch[prop]);\n");
        sb.append("          });\n");
        sb.append("        });\n");
        sb.append("      }\n");
        sb.append("      if (Array.isArray(res.mounts) && window.Aloft) {\n");
        sb.append("        for (const m of res.mounts) {\n");
        sb.append("          if (m && m.action === 'unmount' && typeof window.Aloft.unmount === 'function') window.Aloft.unmount(m.target || '#aloft-app');\n");
        sb.append("          else if (m && m.component && typeof window.Aloft.mount === 'function') await window.Aloft.mount(m.target || '#aloft-app', m.component);\n");
        sb.append("        }\n");
        sb.append("      }\n");
        sb.append("      if (res.slots && typeof res.slots === 'object' && window.Aloft && typeof window.Aloft.setSlot === 'function') {\n");
        sb.append("        for (const sk of Object.keys(res.slots)) await window.Aloft.setSlot(sk, res.slots[sk]);\n");
        sb.append("      }\n");
        sb.append("      if (res.title && typeof res.title === 'string') document.title = res.title;\n");
        sb.append("      if (Array.isArray(res.toasts) && window.Aloft && window.Aloft.ui) {\n");
        sb.append("        for (const t of res.toasts) window.Aloft.ui.notify(t.title || '', t.message || '', t.variant || 'info');\n");
        sb.append("      }\n");
        sb.append("      if (res.navigate && typeof res.navigate === 'string') {\n");
        sb.append("        if (window.Aloft && window.Aloft.router) await window.Aloft.router.push(res.navigate);\n");
        sb.append("        else window.location.href = res.navigate;\n");
        sb.append("      }\n");
        sb.append("    },\n");
        sb.append("    async runBackendUpdate(owner, fn, args, domIds, opts){\n");
        sb.append("      const st = getStore();\n");
        sb.append("      const staticKey = owner + '.' + fn;\n");
        sb.append("      if (opts && opts.staticUpdate && st && typeof st.getCachedStaticUpdate === 'function') {\n");
        sb.append("        const cached = st.getCachedStaticUpdate(staticKey);\n");
        sb.append("        if (cached) {\n");
        sb.append("          await aloft.applyUpdateResult(cached);\n");
        sb.append("          return cached;\n");
        sb.append("        }\n");
        sb.append("      }\n");
        sb.append("      const dom = {};\n");
        sb.append("      (domIds || []).forEach(function(id){\n");
        sb.append("        const el = document.getElementById(id);\n");
        sb.append("        if (el) dom[id] = { value: el.value !== undefined ? el.value : '', textContent: el.textContent || '' };\n");
        sb.append("      });\n");
        sb.append("      const curState = st ? st.snapshot() : fallbackState;\n");
        sb.append("      const res = await fetch('/__aloft/update/' + encodeURIComponent(owner) + '/' + encodeURIComponent(fn), {\n");
        sb.append("        method: 'POST',\n");
        sb.append("        headers: { 'Content-Type': 'application/json' },\n");
        sb.append("        body: JSON.stringify({ args: args || [], dom: dom, state: curState, staticKeys: st ? st.staticKeys() : [], staticVersions: st ? st.staticVersions() : {} })\n");
        sb.append("      });\n");
        sb.append("      const data = await res.json();\n");
        sb.append("      if (opts && opts.staticUpdate && data && data.ok !== false && st && typeof st.cacheStaticUpdate === 'function') {\n");
        sb.append("        st.cacheStaticUpdate(staticKey, data);\n");
        sb.append("      }\n");
        sb.append("      await aloft.applyUpdateResult(data);\n");
        sb.append("      return data;\n");
        sb.append("    },\n");
        sb.append("    async call(target, fn, args){\n");
        sb.append("      const res = await fetch('/__aloft/call/' + encodeURIComponent(target) + '/' + encodeURIComponent(fn), {\n");
        sb.append("        method: 'POST',\n");
        sb.append("        headers: { 'Content-Type': 'application/json' },\n");
        sb.append("        body: JSON.stringify(args || [])\n");
        sb.append("      });\n");
        sb.append("      const data = await res.json();\n");
        sb.append("      const st = getStore();\n");
        sb.append("      if (st && data && typeof data === 'object' && typeof st.applyStaticPayload === 'function') st.applyStaticPayload(data);\n");
        sb.append("      return data;\n");
        sb.append("    },\n");
        sb.append("    async run(name, ...args){\n");
        sb.append("      const fn = aloft.updates[name];\n");
        sb.append("      if (typeof fn === 'function') {\n");
        sb.append("        const out = await fn.apply(stateProxy, args);\n");
        sb.append("        return await aloft.applyUpdateResult(out);\n");
        sb.append("      }\n");
        sb.append("    },\n");
        sb.append("    rebind(){ bindDom(); }\n");
        sb.append("  };\n");
        sb.append("  window.__aloft = aloft;\n\n");
        for (String def : updateDefs) {
            sb.append(def).append("\n");
        }
        for (String listenerDef : staticListenerDefs) {
            sb.append(listenerDef).append("\n");
        }
        sb.append("  function bindDom(){\n");
        sb.append("    document.querySelectorAll('[data-aloft-click]').forEach(function(el){\n");
        sb.append("      if (el.__aloftBoundClick) return; el.__aloftBoundClick = true;\n");
        sb.append("      el.addEventListener('click', function(e){\n");
        sb.append("        e.preventDefault();\n");
        sb.append("        aloft.run(el.getAttribute('data-aloft-click'), e);\n");
        sb.append("      });\n");
        sb.append("    });\n");
        sb.append("    document.querySelectorAll('[data-aloft-input]').forEach(function(el){\n");
        sb.append("      if (el.__aloftBoundInput) return; el.__aloftBoundInput = true;\n");
        sb.append("      el.addEventListener('input', function(e){\n");
        sb.append("        aloft.run(el.getAttribute('data-aloft-input'), el.value, e);\n");
        sb.append("      });\n");
        sb.append("    });\n");
        sb.append("    document.querySelectorAll('[data-aloft-change]').forEach(function(el){\n");
        sb.append("      if (el.__aloftBoundChange) return; el.__aloftBoundChange = true;\n");
        sb.append("      el.addEventListener('change', function(e){\n");
        sb.append("        aloft.run(el.getAttribute('data-aloft-change'), el.value, e);\n");
        sb.append("      });\n");
        sb.append("    });\n");
        sb.append("    document.querySelectorAll('[data-aloft-model]').forEach(function(el){\n");
        sb.append("      if (el.__aloftBoundModel) return; el.__aloftBoundModel = true;\n");
        sb.append("      const key = el.getAttribute('data-aloft-model');\n");
        sb.append("      const existing = getStore() ? getStore().get(key) : fallbackState[key];\n");
        sb.append("      if (existing !== undefined && existing !== null && !el.value) el.value = String(existing);\n");
        sb.append("      else stateProxy[key] = el.value || '';\n");
        sb.append("      el.addEventListener('input', function(){ stateProxy[key] = el.value; });\n");
        sb.append("    });\n");
        sb.append("  }\n");
        sb.append("  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', bindDom);\n");
        sb.append("  else bindDom();\n");
        sb.append("})();\n");
        return sb.toString();
    }

    private void appendUpdateFunctions(
            String ownerName,
            java.util.List<AloftFunctionContainer> updates,
            java.util.List<AloftFunctionContainer> slots,
            java.util.List<AloftFunctionContainer> callables,
            java.util.Set<String> callableClasses,
            java.util.List<String> out
    ) {
        java.util.Map<String, String> localCallables = new java.util.LinkedHashMap<>();
        if (callables != null) {
            for (AloftFunctionContainer c : callables) {
                String target = c.getCallableTarget() != null ? c.getCallableTarget() : ownerName;
                localCallables.put(c.getName(), target);
            }
        }
        java.util.ArrayList<AloftFunctionContainer> all = new java.util.ArrayList<>();
        if (slots != null) all.addAll(slots);
        if (updates != null) all.addAll(updates);

        for (AloftFunctionContainer fn : all) {
            java.util.ArrayList<String> cleanArgs = new java.util.ArrayList<>();
            for (String a : fn.getArgs()) {
                if (a != null) cleanArgs.add(a.replace("#", "").replace("-", "_"));
            }
            StringBuilder def = new StringBuilder();
            if (fn.isBackendUpdate()) {
                // Back-end update: keep server/DB/model code on the server; emit a lightweight proxy
                java.util.ArrayList<String> quotedIds = new java.util.ArrayList<>();
                for (String id : fn.getReferencedDomIds()) {
                    quotedIds.add("'" + id.replace("'", "\\'") + "'");
                }
                def.append("  // Back-end").append(fn.isStaticUpdate() ? " static (session-cached)" : "")
                        .append(" update: runs on server via /__aloft/update/")
                        .append(ownerName).append("/").append(fn.getName()).append("\n");
                def.append("  aloft.updates['").append(fn.getName()).append("'] = async function(")
                        .append(String.join(", ", cleanArgs)).append(") {\n");
                def.append("    return await aloft.runBackendUpdate('").append(ownerName).append("', '")
                        .append(fn.getName()).append("', [").append(String.join(", ", cleanArgs))
                        .append("], [").append(String.join(", ", quotedIds)).append("]")
                        .append(fn.isStaticUpdate() ? ", { staticUpdate: true }" : "")
                        .append(");\n");
                def.append("  };\n");
            } else {
                // Front-end update: pure client validation/UI logic runs directly in the browser
                def.append("  // Front-end update (auto-detected): runs directly in browser\n");
                def.append("  aloft.updates['").append(fn.getName()).append("'] = async function(")
                        .append(String.join(", ", cleanArgs)).append(") {\n");
                ClassAloftObject.emitFunctionBody(fn.getBody(), def, "    ", localCallables, callableClasses);
                def.append("  };\n");
            }
            def.append("  stateProxy['").append(fn.getName()).append("'] = aloft.updates['").append(fn.getName()).append("'];");
            out.add(def.toString());
        }
    }

    private void appendStaticListeners(
            java.util.List<io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener> listeners,
            java.util.List<AloftFunctionContainer> callables,
            String ownerName,
            java.util.Set<String> callableClasses,
            java.util.List<String> out
    ) {
        if (listeners == null || listeners.isEmpty()) return;
        java.util.Map<String, String> localCallables = new java.util.LinkedHashMap<>();
        if (callables != null) {
            for (AloftFunctionContainer c : callables) {
                String target = c.getCallableTarget() != null ? c.getCallableTarget() : ownerName;
                localCallables.put(c.getName(), target);
            }
        }
        for (io.extendedweb.aloft.server.compiler.compile.base.AloftStaticListener sl : listeners) {
            java.util.List<String> params = new java.util.ArrayList<>();
            for (String p : sl.getParams()) {
                if (p != null) params.add(p.replace("#", "").replace("-", "_"));
            }
            if (params.isEmpty()) {
                params.add("value");
                params.add("previous");
            }
            StringBuilder def = new StringBuilder();
            def.append("  if (window.Aloft && typeof window.Aloft.onStaticChange === 'function') {\n");
            def.append("    window.Aloft.onStaticChange('").append(sl.getTargetKey().replace("'", "\\'"))
                    .append("', async function(").append(String.join(", ", params)).append(") {\n");
            def.append("      await (async function(").append(String.join(", ", params)).append(") {\n");
            ClassAloftObject.emitFunctionBody(sl.getBody(), def, "        ", localCallables, callableClasses);
            def.append("      }).call(stateProxy, ").append(String.join(", ", params)).append(");\n");
            def.append("    });\n");
            def.append("  }");
            out.add(def.toString());
        }
    }

    public boolean attachCallableFunction(String targetCallableName, AloftFunctionContainer fn) {
        if (targetCallableName == null || fn == null) return false;
        CallableAloftObject callableObj = callablesByName.get(targetCallableName);
        if (callableObj != null) {
            callableObj.attachFunction(fn);
            return true;
        }
        ArrayList<Object> callables = getList(CallableAloftObject.class, targetCallableName);
        if (!callables.isEmpty() && callables.get(0) instanceof CallableAloftObject c) {
            c.attachFunction(fn);
            return true;
        }
        return false;
    }

    public RouteCache getRouteCache() {
        ArrayList<Route> routes = new ArrayList<>();
        for (RouteGroupAloftObject rg : routeGroupsByName.values()) {
            if (rg != null && __.isset(rg.getRoutes())) {
                routes.addAll(rg.getRoutes());
            }
        }
        return new RouteCache(routes);
    }

    public RouteCache getRouteCache(java.util.List<String> routeGroupNames) {
        ArrayList<Route> routes = new ArrayList<>();
        if (routeGroupNames != null) {
            for (String name : routeGroupNames) {
                RouteGroupAloftObject rg = getRouteGroup(name);
                if (rg != null && __.isset(rg.getRoutes())) {
                    routes.addAll(rg.getRoutes());
                }
            }
        }
        return new RouteCache(routes);
    }

    public _AloftProject buildProject() {
        return buildProject(null);
    }

    public _AloftProject buildProject(AppConfig config) {
        if (this.project == null) return null;
        return this.project.buildProject(config);
    }

    private AppConfig parseConfig(String configPath) {
        return new AppConfig(configPath);
    }

}
