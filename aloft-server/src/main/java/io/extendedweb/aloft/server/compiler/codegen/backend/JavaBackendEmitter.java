package io.extendedweb.aloft.server.compiler.codegen.backend;

import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.lib.application.config.RoutesConfig;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleCss;
import io.extendedweb.aloft.lib.lang.supporting.MountableComponent;
import io.extendedweb.aloft.lib.model.AloftModelField;
import io.extendedweb.aloft.lib.model.AloftModelRelation;
import io.extendedweb.aloft.server.compiler.codegen.AloftTargetEmitter;
import io.extendedweb.aloft.server.compiler.codegen.JavaAstEmitter;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.objects.CallableAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ClassAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ModelAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.QueryAloftObject;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Full Ahead-of-Time (AOT) Java HTTP/HTTPS Backend &amp; Web / Mobile-Web emitter.
 *
 * <p>Generates a standalone Maven project with zero runtime {@code .aloft} parsing:
 * <ul>
 *   <li>AOT compiled {@code _AloftModel} subclasses &amp; JFlux 1.2.1 auto-migration</li>
 *   <li>AOT compiled universal {@code class}es &amp; {@code ::callable} / back-end {@code update} handlers</li>
 *   <li>Pre-compiled {@code classes.js}, {@code updates.js}, SSR HTML templates (when not {@code backend-only})</li>
 *   <li>Optional responsive Mobile-Web PWA {@code manifest.json} + service worker ({@code sw.js})</li>
 *   <li>Executable fat JAR powered by Jetty 12 ({@code AloftHttpServer}) + JDK 25 virtual threads</li>
 * </ul>
 */
public final class JavaBackendEmitter implements AloftTargetEmitter {

    @Override
    public String targetName() {
        return "backend";
    }

    @Override
    public List<Path> emit(AloftAppIR ir, Path outDir) throws IOException {
        List<Path> written = new ArrayList<>();
        Files.createDirectories(outDir);

        String pkg = ir.getPackageName();
        String pkgPath = pkg.replace('.', '/');
        Path javaRoot = outDir.resolve("src/main/java").resolve(pkgPath);
        Path resRoot = outDir.resolve("src/main/resources");
        Path staticRoot = resRoot.resolve("static");
        Files.createDirectories(javaRoot.resolve("models"));
        Files.createDirectories(javaRoot.resolve("queries"));
        Files.createDirectories(javaRoot.resolve("classes"));
        Files.createDirectories(javaRoot.resolve("handlers"));
        Files.createDirectories(staticRoot);

        // 1. pom.xml (executable shaded JAR)
        written.add(write(outDir.resolve("pom.xml"), buildPomXml(ir)));

        // 2. AOT Models
        for (ModelAloftObject model : ir.getModels()) {
            Path p = javaRoot.resolve("models").resolve(model.modelName() + "Model.java");
            written.add(write(p, emitModelClass(model, pkg + ".models")));
        }

        // 2b. AOT Queries (real JFlux 1.2.1 _AloftQuery executors)
        for (QueryAloftObject query : ir.getQueries()) {
            String qName = query.getQueryName();
            if (qName == null || qName.isBlank()) continue;
            Path p = javaRoot.resolve("queries").resolve(qName + "Query.java");
            written.add(write(p, emitQueryClass(query, pkg + ".queries")));
        }

        // 3. AOT Universal Classes
        for (ClassAloftObject clazz : ir.getAllClasses()) {
            if (clazz.hasServerOnlyCode()) continue;
            Path p = javaRoot.resolve("classes").resolve(clazz.getName() + ".java");
            written.add(write(p, JavaAstEmitter.emitUniversalClass(clazz, pkg + ".classes")));
        }

        // 4. AOT Backend Update & Callable Dispatchers (full compiled AST bodies!)
        Path dispatcherPath = javaRoot.resolve("handlers").resolve("AloftRpcDispatcher.java");
        written.add(write(dispatcherPath, emitRpcDispatcher(ir, pkg)));

        // 5. Static Web / Mobile-Web Assets (unless backend-only)
        BuildConfig.BackendTargetConfig beCfg = ir.getBuildConfig().getBackend();
        BuildConfig.WebTargetConfig webCfg = ir.getBuildConfig().getWeb();
        boolean serveWeb = !"backend-only".equalsIgnoreCase(beCfg.getMode()) && webCfg.isEnabled();
        boolean mobileWeb = webCfg.isMobileWeb() || "mobile-web".equalsIgnoreCase(beCfg.getMode());

        Map<String, String> pageBodyHashes = new LinkedHashMap<>();
        Map<String, String> componentHashes = new LinkedHashMap<>();

        if (serveWeb) {
            written.add(write(staticRoot.resolve("classes.js"), ir.getPrecompiledClassesJs() == null ? "" : ir.getPrecompiledClassesJs()));
            written.add(write(staticRoot.resolve("updates.js"), ir.getPrecompiledUpdatesJs() == null ? "" : ir.getPrecompiledUpdatesJs()));
            written.add(write(staticRoot.resolve("client.js"), readClasspathUtf8("/js/aloft.bundle.js")));

            // Map each page name to its primary route path for SPA data-aloft-route seeding
            Map<String, String> pagePrimaryRoutes = new LinkedHashMap<>();
            for (AloftAppIR.RouteIR route : ir.getRoutes()) {
                if (route.getTargetType() == Route.RouteTargetType.PAGE) {
                    pagePrimaryRoutes.putIfAbsent(route.getTargetName(), route.getPath());
                }
            }

            // Pre-render each page's SSR template + inner body fragment + SHA-256 content hash
            for (AloftAppIR.PageIR pageIr : ir.getPages().values()) {
                String primaryRoute = pagePrimaryRoutes.getOrDefault(pageIr.getName(), "/");
                RenderedFragment rendered = renderPageBodyFragment(ir, pageIr);
                String hash = shortSha256(rendered.bodyHtml);
                pageBodyHashes.put(pageIr.getName(), hash);
                written.add(write(staticRoot.resolve("body_" + pageIr.getName() + ".html"), rendered.bodyHtml));
                String html = buildStaticPageHtml(ir, pageIr, primaryRoute, rendered.bodyHtml, rendered.componentCss, hash, mobileWeb);
                written.add(write(staticRoot.resolve("page_" + pageIr.getName() + ".html"), html));
            }

            // Pre-render every component HTML fragment + SHA-256 content hash for SPA mount()
            for (AloftAppIR.ComponentIR compIr : ir.getComponents().values()) {
                String compHtml = renderComponentFragment(ir, compIr);
                String hash = shortSha256(compHtml);
                componentHashes.put(compIr.getName(), hash);
                written.add(write(staticRoot.resolve("comp_" + compIr.getName() + ".html"), compHtml));
            }

            if (mobileWeb || webCfg.isPwa()) {
                written.add(write(staticRoot.resolve("manifest.json"), buildPwaManifest(ir)));
                written.add(write(staticRoot.resolve("sw.js"), buildServiceWorker(ir)));
            }
        }

        // 6. Main Application Entrypoint (AloftApplication.java)
        Path appPath = javaRoot.resolve("AloftApplication.java");
        written.add(write(appPath, emitAloftApplication(ir, pkg, serveWeb, mobileWeb, pageBodyHashes, componentHashes)));

        return written;
    }

    private static String buildPomXml(AloftAppIR ir) {
        String artifactId = ir.getProjectId().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>%s</groupId>
                    <artifactId>%s-backend</artifactId>
                    <version>%s</version>
                    <properties>
                        <maven.compiler.release>25</maven.compiler.release>
                        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                    </properties>
                    <dependencies>
                        <dependency>
                            <groupId>io.extendedweb.aloft</groupId>
                            <artifactId>aloft-bridge</artifactId>
                            <version>1.0</version>
                        </dependency>
                        <dependency>
                            <groupId>io.extendedweb.aloft</groupId>
                            <artifactId>lib</artifactId>
                            <version>1.0</version>
                        </dependency>
                        <dependency>
                            <groupId>io.extendedweb.aloft</groupId>
                            <artifactId>server</artifactId>
                            <version>1.0</version>
                        </dependency>
                        <dependency>
                            <groupId>com.fortrow</groupId>
                            <artifactId>jflux</artifactId>
                            <version>1.2.1</version>
                        </dependency>
                    </dependencies>
                    <build>
                        <plugins>
                            <plugin>
                                <groupId>org.apache.maven.plugins</groupId>
                                <artifactId>maven-shade-plugin</artifactId>
                                <version>3.6.0</version>
                                <executions>
                                    <execution>
                                        <phase>package</phase>
                                        <goals><goal>shade</goal></goals>
                                        <configuration>
                                            <transformers>
                                                <transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
                                                    <mainClass>%s.AloftApplication</mainClass>
                                                </transformer>
                                                <transformer implementation="org.apache.maven.plugins.shade.resource.ServicesResourceTransformer"/>
                                            </transformers>
                                        </configuration>
                                    </execution>
                                </executions>
                            </plugin>
                        </plugins>
                    </build>
                </project>
                """.formatted(ir.getPackageName(), artifactId, ir.getVersion(), ir.getPackageName());
    }

    private static String emitModelClass(ModelAloftObject model, String pkg) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        sb.append("import com.fortrow.jflux.db.Db;\n");
        sb.append("import io.extendedweb.aloft.lib._AloftModel;\n");
        sb.append("import io.extendedweb.aloft.lib.lang.types.base.T;\n");
        sb.append("import io.extendedweb.aloft.lib.model.AloftModelField;\n");
        sb.append("import io.extendedweb.aloft.lib.model.AloftModelRelation;\n");
        sb.append("import java.util.*;\n\n");
        sb.append("public final class ").append(model.modelName()).append("Model {\n\n");
        sb.append("    public static _AloftModel build(Db db) {\n");
        sb.append("        _AloftModel m = new _AloftModel(")
                .append(JavaAstEmitter.quote(model.modelName())).append(", ")
                .append(JavaAstEmitter.quote(model.connectionName())).append(");\n");
        sb.append("        m.setTableName(").append(JavaAstEmitter.quote(model.getTableName())).append(");\n");
        sb.append("        m.setPrimaryKey(").append(JavaAstEmitter.quote(model.getPrimaryKey())).append(");\n");
        sb.append("        m.setTimestamps(").append(model.usesTimestamps()).append(");\n");
        sb.append("        m.setSoftDeletes(").append(model.usesSoftDeletes()).append(");\n");
        for (AloftModelField f : model.getModelFields()) {
            sb.append("        {\n");
            sb.append("            AloftModelField f = new AloftModelField(")
                    .append(JavaAstEmitter.quote(f.getName())).append(", ")
                    .append(JavaAstEmitter.quote(f.getColumnName())).append(", ")
                    .append(JavaAstEmitter.quote(f.getTypeName())).append(", T.dynamic());\n");
            sb.append("            f.setRequired(").append(f.isRequired()).append(");\n");
            sb.append("            f.setStatic(").append(f.isStatic()).append(");\n");
            sb.append("            f.setPrimaryKey(").append(f.isPrimaryKey()).append(");\n");
            sb.append("            f.setAutoIncrement(").append(f.isAutoIncrement()).append(");\n");
            sb.append("            f.setHidden(").append(f.isHidden()).append(");\n");
            if (f.getDefaultValue() != null) {
                sb.append("            f.setDefaultValue(").append(JavaAstEmitter.quote(String.valueOf(f.getDefaultValue()))).append(");\n");
            }
            sb.append("            m.addField(f);\n");
            sb.append("        }\n");
        }
        if (!model.getFillable().isEmpty()) {
            sb.append("        m.setFillable(List.of(").append(quoteList(model.getFillable())).append("));\n");
        }
        if (!model.getHidden().isEmpty()) {
            sb.append("        m.setHidden(List.of(").append(quoteList(model.getHidden())).append("));\n");
        }
        for (AloftModelRelation rel : model.getRelations()) {
            sb.append("        m.addRelation(new AloftModelRelation(AloftModelRelation.RelationType.")
                    .append(rel.getType().name()).append(", ")
                    .append(JavaAstEmitter.quote(rel.getName())).append(", ")
                    .append(JavaAstEmitter.quote(rel.getRelatedModel())).append(", ")
                    .append(JavaAstEmitter.quote(rel.getForeignKey())).append(", ")
                    .append(JavaAstEmitter.quote(rel.getLocalKey())).append(", ")
                    .append(rel.getPivotTable() == null ? "null" : JavaAstEmitter.quote(rel.getPivotTable())).append("));\n");
        }
        sb.append("        if (db != null) m.on(db);\n");
        sb.append("        return m;\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String emitQueryClass(QueryAloftObject query, String pkg) {
        String qName = query.getQueryName();
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        sb.append("import com.fortrow.jflux.db.Db;\n");
        sb.append("import com.fortrow.jflux.db.supporting.sql.JoinTypes;\n");
        sb.append("import io.extendedweb.aloft.lib._AloftModel;\n");
        sb.append("import io.extendedweb.aloft.lib._AloftQuery;\n");
        sb.append("import java.util.*;\n\n");
        sb.append("public final class ").append(qName).append("Query {\n\n");
        sb.append("    public static _AloftQuery build(Db db, Map<String, _AloftModel> models) {\n");
        sb.append("        _AloftQuery q = new _AloftQuery(").append(JavaAstEmitter.quote(qName)).append(");\n");
        sb.append("        q.connection(").append(JavaAstEmitter.quote(query.connectionName())).append(");\n");
        sb.append("        q.action(_AloftQuery.Action.").append((query.getAction() != null ? query.getAction() : io.extendedweb.aloft.lib._AloftQuery.Action.SELECT).name()).append(");\n");
        if (query.getFromTarget() != null && !query.getFromTarget().isBlank()) {
            sb.append("        if (models != null && models.containsKey(").append(JavaAstEmitter.quote(query.getFromTarget())).append(")) {\n");
            sb.append("            q.forModel(models.get(").append(JavaAstEmitter.quote(query.getFromTarget())).append("));\n");
            sb.append("        } else {\n");
            sb.append("            q.from(").append(JavaAstEmitter.quote(query.getFromTarget())).append(");\n");
            sb.append("        }\n");
        }
        if (query.getExplicitTable() != null && !query.getExplicitTable().isBlank()) {
            sb.append("        q.from(").append(JavaAstEmitter.quote(query.getExplicitTable())).append(");\n");
        }
        sb.append("        if (db != null) q.on(db);\n");
        for (io.extendedweb.aloft.lib._AloftQuery.ParamDef p : query.getParams()) {
            sb.append("        q.addParam(").append(JavaAstEmitter.quote(p.getName())).append(", ")
                    .append(JavaAstEmitter.quote(p.getType())).append(", ")
                    .append(emitQueryValue(p.getDefaultValue())).append(");\n");
        }
        if (!query.getSelectColumns().isEmpty()) {
            sb.append("        q.select(").append(quoteList(query.getSelectColumns())).append(");\n");
        }
        for (io.extendedweb.aloft.lib._AloftQuery.WhereDef w : query.getWhereClauses()) {
            sb.append("        q.addWhere(new _AloftQuery.WhereDef(_AloftQuery.WhereDef.Kind.")
                    .append(w.getKind().name()).append(", ")
                    .append(JavaAstEmitter.quote(w.getColumn())).append(", ")
                    .append(w.getOperator() == null ? "null" : JavaAstEmitter.quote(w.getOperator())).append(", ")
                    .append(emitQueryValue(w.getValue())).append("));\n");
        }
        if (!query.getWriteValues().isEmpty()) {
            sb.append("        Map<String, Object> vals = new LinkedHashMap<>();\n");
            for (Map.Entry<String, Object> e : query.getWriteValues().entrySet()) {
                sb.append("        vals.put(").append(JavaAstEmitter.quote(e.getKey())).append(", ")
                        .append(emitQueryValue(e.getValue())).append(");\n");
            }
            sb.append("        q.setAll(vals);\n");
        }
        for (io.extendedweb.aloft.lib._AloftQuery.JoinDef j : query.getJoins()) {
            sb.append("        q.join(JoinTypes.").append(j.getType().name()).append(", ")
                    .append(JavaAstEmitter.quote(j.getTable())).append(", ")
                    .append(JavaAstEmitter.quote(j.getLeftCol())).append(", ")
                    .append(JavaAstEmitter.quote(j.getOperator())).append(", ")
                    .append(JavaAstEmitter.quote(j.getRightCol())).append(");\n");
        }
        if (query.getOrderByColumn() != null && !query.getOrderByColumn().isBlank()) {
            sb.append("        q.orderBy(").append(JavaAstEmitter.quote(query.getOrderByColumn())).append(", ")
                    .append(JavaAstEmitter.quote(query.getOrderByDirection())).append(");\n");
        }
        if (query.getGroupByColumn() != null && !query.getGroupByColumn().isBlank()) {
            sb.append("        q.groupBy(").append(JavaAstEmitter.quote(query.getGroupByColumn())).append(");\n");
        }
        if (query.getHavingColumn() != null && !query.getHavingColumn().isBlank()) {
            sb.append("        q.having(").append(JavaAstEmitter.quote(query.getHavingColumn())).append(", ")
                    .append(JavaAstEmitter.quote(query.getHavingOperator())).append(", ")
                    .append(emitQueryValue(query.getHavingValue())).append(");\n");
        }
        sb.append("        q.distinct(").append(query.isDistinct()).append(");\n");
        sb.append("        q.single(").append(query.isSingle()).append(");\n");
        sb.append("        q.withTrashed(").append(query.isWithTrashed()).append(");\n");
        if (query.getLimitValue() != null) sb.append("        q.limit(").append(emitQueryValue(query.getLimitValue())).append(");\n");
        if (query.getOffsetValue() != null) sb.append("        q.offset(").append(emitQueryValue(query.getOffsetValue())).append(");\n");
        sb.append("        return q;\n");
        sb.append("    }\n\n");
        sb.append("    public static Object execute(Db db, Map<String, _AloftModel> models, Object... args) {\n");
        sb.append("        return build(db, models).call(args);\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String emitQueryValue(Object v) {
        if (v == null) return "null";
        if (v instanceof io.extendedweb.aloft.lib._AloftQuery.ParamRef pr) {
            return "new _AloftQuery.ParamRef(" + JavaAstEmitter.quote(pr.getName()) + ")";
        }
        if (v instanceof Boolean b) return b.toString();
        if (v instanceof Number n) return n.toString();
        return JavaAstEmitter.quote(String.valueOf(v));
    }

    private static String emitRpcDispatcher(AloftAppIR ir, String pkg) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(".handlers;\n\n");
        sb.append("import com.fortrow.jflux.db.Db;\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftDomRegistry;\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftJson;\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftReactiveState;\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftRt;\n");
        sb.append("import io.extendedweb.aloft.lib._AloftModel;\n");
        sb.append("import io.extendedweb.aloft.lib.model.AloftModelCollection;\n");
        sb.append("import io.extendedweb.aloft.lib.model.AloftModelObject;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.AloftSessionManager;\n");
        if (!ir.getModels().isEmpty()) sb.append("import ").append(pkg).append(".models.*;\n");
        if (!ir.getQueries().isEmpty()) sb.append("import ").append(pkg).append(".queries.*;\n");
        if (!ir.getFrontendClasses().isEmpty()) sb.append("import ").append(pkg).append(".classes.*;\n");
        sb.append("import java.util.*;\n\n");
        sb.append("/** Full AOT-compiled RPC, query, model, and back-end update dispatcher (zero .aloft parsing at runtime). */\n");
        sb.append("public final class AloftRpcDispatcher {\n\n");
        sb.append("    private final Db db;\n");
        sb.append("    private final Map<String, _AloftModel> models = new LinkedHashMap<>();\n");
        for (ModelAloftObject m : ir.getModels()) {
            sb.append("    private final _AloftModel ").append(m.modelName()).append(";\n");
        }
        sb.append("\n    public AloftRpcDispatcher(Db db) {\n");
        sb.append("        this.db = db;\n");
        for (ModelAloftObject m : ir.getModels()) {
            sb.append("        this.").append(m.modelName()).append(" = ").append(m.modelName()).append("Model.build(db);\n");
            sb.append("        models.put(").append(JavaAstEmitter.quote(m.modelName())).append(", this.").append(m.modelName()).append(");\n");
        }
        sb.append("    }\n\n");

        sb.append("    public void migrateAll() {\n");
        sb.append("        if (db == null) return;\n");
        sb.append("        for (_AloftModel m : models.values()) m.migrate(db);\n");
        sb.append("    }\n\n");

        sb.append("    public _AloftModel model(String name) { return models.get(name); }\n");
        sb.append("    public Map<String, _AloftModel> getModels() { return Collections.unmodifiableMap(models); }\n");
        sb.append("    public void attachSessionManager(AloftSessionManager sm) {\n");
        sb.append("        if (sm == null) return;\n");
        sb.append("        for (_AloftModel m : models.values()) sm.attachModel(m);\n");
        sb.append("    }\n\n");

        // Named query helper methods callable directly from compiled ::callable and back-end update bodies
        for (QueryAloftObject q : ir.getQueries()) {
            String qName = q.getQueryName();
            if (qName == null || qName.isBlank()) continue;
            List<String> paramDecls = new ArrayList<>();
            List<String> paramRefs = new ArrayList<>();
            for (io.extendedweb.aloft.lib._AloftQuery.ParamDef p : q.getParams()) {
                paramDecls.add("Object " + p.getName());
                paramRefs.add(p.getName());
            }
            sb.append("    private Object ").append(qName).append("(").append(String.join(", ", paramDecls)).append(") {\n");
            sb.append("        return ").append(qName).append("Query.execute(db, models")
                    .append(paramRefs.isEmpty() ? "" : ", " + String.join(", ", paramRefs)).append(");\n");
            sb.append("    }\n\n");
        }

        // Compiled ::callable methods
        List<String[]> callableSwitchCases = new ArrayList<>();
        for (CallableAloftObject c : ir.getCallables()) {
            List<AloftFunctionContainer> allFns = new ArrayList<>();
            allFns.addAll(c.getFunctionContainers());
            allFns.addAll(c.getAttachedFunctions());
            for (AloftFunctionContainer fn : allFns) {
                String javaMethod = "call_" + c.getName() + "_" + fn.getName();
                sb.append(JavaAstEmitter.emitBackendCallableMethod(javaMethod, fn, Collections.emptySet())).append("\n");
                callableSwitchCases.add(new String[]{c.getName() + "::" + fn.getName(), javaMethod, String.valueOf(fn.getArgs().size())});
            }
        }

        // Compiled back-end void update methods (components AND pages)
        List<String[]> updateSwitchCases = new ArrayList<>();
        Set<String> allDeclaredStaticKeys = new LinkedHashSet<>();
        for (ModelAloftObject m : ir.getModels()) {
            for (String sf : m.getStaticFieldNames()) {
                allDeclaredStaticKeys.add(m.modelName() + "." + sf);
                allDeclaredStaticKeys.add(sf);
            }
        }
        for (AloftAppIR.ComponentIR comp : ir.getComponents().values()) {
            Set<String> stateVars = new LinkedHashSet<>();
            for (var v : comp.getDeclaredVars()) {
                stateVars.add(v.getIdentifier());
                if (v.isStatic()) allDeclaredStaticKeys.add(v.getIdentifier());
            }
            for (AloftFunctionContainer fn : comp.getBackendUpdates()) {
                String javaMethod = "update_" + comp.getName() + "_" + fn.getName();
                sb.append(JavaAstEmitter.emitBackendUpdateMethod(javaMethod, fn, stateVars)).append("\n");
                updateSwitchCases.add(new String[]{comp.getName() + "." + fn.getName(), javaMethod, String.valueOf(fn.getArgs().size())});
            }
        }
        for (AloftAppIR.PageIR page : ir.getPages().values()) {
            Set<String> stateVars = new LinkedHashSet<>();
            for (var v : page.getSource().getDeclaredVariables()) {
                stateVars.add(v.getIdentifier());
                if (v.isStatic()) allDeclaredStaticKeys.add(v.getIdentifier());
            }
            for (AloftFunctionContainer fn : page.getBackendUpdates()) {
                String javaMethod = "update_page_" + page.getName() + "_" + fn.getName();
                sb.append(JavaAstEmitter.emitBackendUpdateMethod(javaMethod, fn, stateVars)).append("\n");
                updateSwitchCases.add(new String[]{page.getName() + "." + fn.getName(), javaMethod, String.valueOf(fn.getArgs().size())});
            }
        }

        sb.append("    public Map<String, Long> getStaticVersions() {\n");
        sb.append("        Map<String, Long> versions = new LinkedHashMap<>();\n");
        sb.append("        for (Map.Entry<String, _AloftModel> e : models.entrySet()) {\n");
        sb.append("            if (!e.getValue().getStaticFields().isEmpty()) {\n");
        sb.append("                versions.put(e.getKey(), e.getValue().getStaticRevision());\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        return versions;\n");
        sb.append("    }\n\n");

        sb.append("    public Map<String, Object> buildStaticSyncPayload(Map<String, Object> clientVersions) {\n");
        sb.append("        Map<String, Object> sync = new LinkedHashMap<>();\n");
        sb.append("        Map<String, Long> serverVersions = getStaticVersions();\n");
        sb.append("        if (!serverVersions.isEmpty()) sync.put(\"staticVersions\", serverVersions);\n");
        sb.append("        Map<String, Object> refreshed = new LinkedHashMap<>();\n");
        sb.append("        boolean allMatch = true;\n");
        sb.append("        for (Map.Entry<String, _AloftModel> e : models.entrySet()) {\n");
        sb.append("            _AloftModel m = e.getValue();\n");
        sb.append("            if (m.getStaticFields().isEmpty()) continue;\n");
        sb.append("            long sRev = m.getStaticRevision();\n");
        sb.append("            long cRev = -1L;\n");
        sb.append("            if (clientVersions != null && clientVersions.get(e.getKey()) instanceof Number n) cRev = n.longValue();\n");
        sb.append("            if (cRev >= 0 && cRev < sRev) {\n");
        sb.append("                allMatch = false;\n");
        sb.append("                refreshed.putAll(m.getLastStaticValues());\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        sync.put(\"staticCacheHit\", allMatch);\n");
        sb.append("        if (!refreshed.isEmpty()) sync.put(\"staticState\", toJsonSafe(refreshed));\n");
        sb.append("        return sync;\n");
        sb.append("    }\n\n");

        // Handle POST /__aloft/call/:target/:fn
        sb.append("    public String handleCall(String target, String fn, List<Object> args) {\n");
        sb.append("        String key = target + \"::\" + fn;\n");
        sb.append("        Map<String, Object> out = new LinkedHashMap<>();\n");
        sb.append("        _AloftModel.beginStaticChangeCapture();\n");
        sb.append("        List<_AloftModel.StaticChangeEvent> staticEvents;\n");
        sb.append("        try {\n");
        sb.append("            switch (key) {\n");
        for (String[] entry : callableSwitchCases) {
            int arity = Integer.parseInt(entry[2]);
            List<String> callArgs = new ArrayList<>();
            for (int i = 0; i < arity; i++) callArgs.add("arg(args, " + i + ")");
            sb.append("                case ").append(JavaAstEmitter.quote(entry[0])).append(" -> {\n");
            sb.append("                    Object result = ").append(entry[1]).append("(").append(String.join(", ", callArgs)).append(");\n");
            sb.append("                    out.put(\"ok\", true);\n");
            sb.append("                    out.put(\"result\", toJsonSafe(result));\n");
            sb.append("                    if (result instanceof AloftModelObject rec && rec.getModel() != null) {\n");
            sb.append("                        Map<String, Object> st = rec.getModel().extractStaticValues(rec);\n");
            sb.append("                        if (!st.isEmpty()) out.put(\"staticState\", toJsonSafe(st));\n");
            sb.append("                    }\n");
            sb.append("                }\n");
        }
        sb.append("                default -> {\n");
        sb.append("                    out.put(\"ok\", false);\n");
        sb.append("                    out.put(\"error\", \"Unknown callable: \" + key);\n");
        sb.append("                }\n");
        sb.append("            }\n");
        sb.append("        } finally {\n");
        sb.append("            staticEvents = _AloftModel.endStaticChangeCapture();\n");
        sb.append("        }\n");
        sb.append("        if (!staticEvents.isEmpty()) {\n");
        sb.append("            List<Map<String, Object>> evts = new ArrayList<>();\n");
        sb.append("            for (_AloftModel.StaticChangeEvent e : staticEvents) evts.add(e.toMap());\n");
        sb.append("            out.put(\"staticUpdated\", evts);\n");
        sb.append("            out.put(\"staticVersions\", getStaticVersions());\n");
        sb.append("        }\n");
        sb.append("        return AloftJson.stringify(out);\n");
        sb.append("    }\n\n");

        // Handle POST /__aloft/update/:owner/:fn
        sb.append("    @SuppressWarnings(\"unchecked\")\n");
        sb.append("    public String handleUpdate(String owner, String fn, Map<String, Object> payload) {\n");
        sb.append("        return handleUpdate(owner, fn, payload, null, null);\n");
        sb.append("    }\n\n");
        sb.append("    @SuppressWarnings(\"unchecked\")\n");
        sb.append("    public String handleUpdate(String owner, String fn, Map<String, Object> payload, AloftSessionManager sessionManager, AloftSessionManager.AloftSession session) {\n");
        sb.append("        AloftDomRegistry dom = new AloftDomRegistry();\n");
        sb.append("        AloftReactiveState state = new AloftReactiveState();\n");
        if (!allDeclaredStaticKeys.isEmpty()) {
            sb.append("        state.markStaticKeys(List.of(").append(quoteList(new ArrayList<>(allDeclaredStaticKeys))).append("));\n");
        }
        sb.append("        List<Object> args = List.of();\n");
        sb.append("        if (payload != null) {\n");
        sb.append("            if (payload.get(\"args\") instanceof List<?> al) args = (List<Object>) al;\n");
        sb.append("            if (payload.get(\"dom\") instanceof Map<?, ?> dm) dom.applyDomPatch((Map<String, ?>) dm);\n");
        sb.append("            if (payload.get(\"state\") instanceof Map<?, ?> sm) state.applyStatePatch((Map<String, Object>) sm);\n");
        sb.append("        }\n");
        sb.append("        String key = owner + \".\" + fn;\n");
        sb.append("        boolean matched = false;\n");
        sb.append("        if (session != null) AloftSessionManager.setActiveSession(session);\n");
        sb.append("        _AloftModel.beginStaticChangeCapture();\n");
        sb.append("        List<_AloftModel.StaticChangeEvent> staticEvents;\n");
        sb.append("        try {\n");
        sb.append("            switch (key) {\n");
        for (String[] entry : updateSwitchCases) {
            int arity = Integer.parseInt(entry[2]);
            List<String> callArgs = new ArrayList<>();
            callArgs.add("dom");
            callArgs.add("state");
            for (int i = 0; i < arity; i++) callArgs.add("arg(args, " + i + ")");
            sb.append("                case ").append(JavaAstEmitter.quote(entry[0])).append(" -> {\n");
            sb.append("                    matched = true;\n");
            sb.append("                    ").append(entry[1]).append("(").append(String.join(", ", callArgs)).append(");\n");
            sb.append("                }\n");
        }
        sb.append("                default -> { }\n");
        sb.append("            }\n");
        sb.append("        } finally {\n");
        sb.append("            staticEvents = _AloftModel.endStaticChangeCapture();\n");
        sb.append("            AloftSessionManager.clearActiveSession();\n");
        sb.append("        }\n");
        sb.append("        Map<String, Object> res = new LinkedHashMap<>();\n");
        sb.append("        res.put(\"ok\", matched);\n");
        sb.append("        if (!matched) res.put(\"error\", \"Unknown backend update: \" + key);\n");
        sb.append("        res.put(\"state\", toJsonSafe(state.toStateMap()));\n");
        sb.append("        res.put(\"dom\", dom.toDomSnapshotMap());\n");
        sb.append("        if (!state.getPendingMounts().isEmpty()) res.put(\"mounts\", state.getPendingMounts());\n");
        sb.append("        if (!state.getPendingSlots().isEmpty()) res.put(\"slots\", state.getPendingSlots());\n");
        sb.append("        if (state.getPendingTitle() != null) res.put(\"title\", state.getPendingTitle());\n");
        sb.append("        if (!state.getPendingToasts().isEmpty()) res.put(\"toasts\", state.getPendingToasts());\n");
        sb.append("        if (state.getPendingNavigate() != null) res.put(\"navigate\", state.getPendingNavigate());\n");
        sb.append("        if (state.isPendingLogout()) {\n");
        sb.append("            if (sessionManager != null && session != null) sessionManager.logout(session);\n");
        sb.append("            res.put(\"authenticated\", false);\n");
        sb.append("            res.put(\"clearSession\", true);\n");
        sb.append("        } else if (state.getPendingLoginUser() != null) {\n");
        sb.append("            if (sessionManager != null && session != null) {\n");
        sb.append("                Object lu = state.getPendingLoginUser();\n");
        sb.append("                if (lu instanceof AloftModelObject rec) {\n");
        sb.append("                    sessionManager.login(session, rec);\n");
        sb.append("                    if (rec.getModel() != null) state.mergeStatic(rec.getModel().extractStaticValues(rec));\n");
        sb.append("                } else {\n");
        sb.append("                    sessionManager.login(session, lu, null, \"member\", state.getStaticState());\n");
        sb.append("                }\n");
        sb.append("            }\n");
        sb.append("            res.put(\"authenticated\", true);\n");
        sb.append("        }\n");
        sb.append("        if (!staticEvents.isEmpty()) {\n");
        sb.append("            List<Map<String, Object>> evts = new ArrayList<>();\n");
        sb.append("            for (_AloftModel.StaticChangeEvent e : staticEvents) {\n");
        sb.append("                Map<String, Object> em = e.toMap();\n");
        sb.append("                if (session != null) em.put(\"version\", session.getStaticRevision(e.modelName()));\n");
        sb.append("                evts.add(em);\n");
        sb.append("                state.setStatic(e.key(), e.newValue());\n");
        sb.append("                state.setStatic(e.fieldName(), e.newValue());\n");
        sb.append("            }\n");
        sb.append("            res.put(\"staticUpdated\", evts);\n");
        sb.append("            if (session != null) session.drainPendingStaticUpdates();\n");
        sb.append("        }\n");
        sb.append("        if (state.hasStaticState()) res.put(\"staticState\", toJsonSafe(state.getStaticState()));\n");
        sb.append("        Map<String, Long> versions = session != null ? session.getAllStaticRevisions(getStaticVersions().keySet()) : getStaticVersions();\n");
        sb.append("        if (!versions.isEmpty()) res.put(\"staticVersions\", versions);\n");
        sb.append("        return AloftJson.stringify(res);\n");
        sb.append("    }\n\n");

        sb.append("    private static Object arg(List<Object> args, int idx) {\n");
        sb.append("        return (args != null && idx < args.size()) ? args.get(idx) : null;\n");
        sb.append("    }\n\n");

        sb.append("    private static Object toJsonSafe(Object v) {\n");
        sb.append("        if (v == null) return null;\n");
        sb.append("        if (v instanceof AloftModelObject obj) return obj.toMap();\n");
        sb.append("        if (v instanceof AloftModelCollection col) return col.toMaps();\n");
        sb.append("        if (v instanceof Map<?, ?> m) {\n");
        sb.append("            Map<String, Object> out = new LinkedHashMap<>();\n");
        sb.append("            for (Map.Entry<?, ?> e : m.entrySet()) out.put(String.valueOf(e.getKey()), toJsonSafe(e.getValue()));\n");
        sb.append("            return out;\n");
        sb.append("        }\n");
        sb.append("        if (v instanceof Collection<?> c) {\n");
        sb.append("            List<Object> out = new ArrayList<>();\n");
        sb.append("            for (Object item : c) out.add(toJsonSafe(item));\n");
        sb.append("            return out;\n");
        sb.append("        }\n");
        sb.append("        return v;\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String emitAloftApplication(AloftAppIR ir, String pkg, boolean serveWeb, boolean mobileWeb,
                                                Map<String, String> pageBodyHashes, Map<String, String> componentHashes) {
        BuildConfig.BackendTargetConfig beCfg = ir.getBuildConfig().getBackend();
        RoutesConfig endpoints = ir.getEndpoints();
        String stateEndpoint = normalizeEndpoint(endpoints != null ? endpoints.state() : null, "/state");
        String jsEndpoint = normalizeEndpoint(endpoints != null ? endpoints.javascript() : null, "/js");
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        sb.append("import com.fortrow.jflux.db.Db;\n");
        sb.append("import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;\n");
        sb.append("import io.extendedweb.aloft.bridge.AloftJson;\n");
        sb.append("import io.extendedweb.aloft.lib.DefaultModule;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.AloftHttpServer;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.AloftSecurityPolicy;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.AloftServerConfig;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.AloftSessionManager;\n");
        sb.append("import io.extendedweb.aloft.server.base.http.engine.FastRouter;\n");
        sb.append("import ").append(pkg).append(".handlers.AloftRpcDispatcher;\n");
        sb.append("import java.io.InputStream;\n");
        sb.append("import java.nio.charset.StandardCharsets;\n");
        sb.append("import java.util.*;\n\n");
        sb.append("/**\n");
        sb.append(" * AOT-compiled standalone HTTP/HTTPS application for ").append(ir.getDisplayName()).append(".\n");
        sb.append(" * Mode: ").append(beCfg.getMode()).append(" | Mobile-Web: ").append(mobileWeb).append("\n");
        sb.append(" */\n");
        sb.append("public final class AloftApplication {\n\n");
        sb.append("    public static final String APP_NAME = ").append(JavaAstEmitter.quote(ir.getDisplayName())).append(";\n");
        sb.append("    public static final String APP_VERSION = ").append(JavaAstEmitter.quote(ir.getVersion())).append(";\n");
        sb.append("    public static final String BACKEND_MODE = ").append(JavaAstEmitter.quote(beCfg.getMode())).append(";\n");
        sb.append("    public static final boolean SERVE_WEB = ").append(serveWeb).append(";\n");
        sb.append("    public static final boolean MOBILE_WEB = ").append(mobileWeb).append(";\n");
        sb.append("    public static final String STATE_ENDPOINT = ").append(JavaAstEmitter.quote(stateEndpoint)).append(";\n");
        sb.append("    public static final String JS_ENDPOINT = ").append(JavaAstEmitter.quote(jsEndpoint)).append(";\n\n");

        // Pre-computed route -> [pageName, title, hash] and component -> hash tables
        sb.append("    private static final Map<String, String[]> ROUTE_VIEWS = new LinkedHashMap<>();\n");
        sb.append("    private static final Map<String, List<String>> ROUTE_MIDDLEWARE = new LinkedHashMap<>();\n");
        sb.append("    private static final Map<String, String> COMPONENT_HASHES = new LinkedHashMap<>();\n");
        sb.append("    static {\n");
        if (serveWeb) {
            for (AloftAppIR.RouteIR route : ir.getRoutes()) {
                if (route.getTargetType() == Route.RouteTargetType.PAGE && ir.getPages().containsKey(route.getTargetName())) {
                    AloftAppIR.PageIR p = ir.getPages().get(route.getTargetName());
                    String h = pageBodyHashes.getOrDefault(p.getName(), "");
                    String normKey = normalizeRouteKey(route.getPath());
                    sb.append("        ROUTE_VIEWS.put(").append(JavaAstEmitter.quote(normKey))
                            .append(", new String[]{")
                            .append(JavaAstEmitter.quote(p.getName())).append(", ")
                            .append(JavaAstEmitter.quote(p.getTitle())).append(", ")
                            .append(JavaAstEmitter.quote(h)).append("});\n");
                    if (p.getMiddlewareNames() != null && !p.getMiddlewareNames().isEmpty()) {
                        sb.append("        ROUTE_MIDDLEWARE.put(").append(JavaAstEmitter.quote(normKey))
                                .append(", List.of(").append(quoteList(p.getMiddlewareNames())).append("));\n");
                    }
                }
            }
            for (Map.Entry<String, String> ce : componentHashes.entrySet()) {
                sb.append("        COMPONENT_HASHES.put(").append(JavaAstEmitter.quote(ce.getKey())).append(", ")
                        .append(JavaAstEmitter.quote(ce.getValue())).append(");\n");
            }
        }
        sb.append("    }\n\n");

        sb.append("    public static void main(String[] args) throws Exception {\n");
        sb.append("        int port = envInt(\"ALOFT_PORT\", ").append(beCfg.getHttpPort()).append(");\n");
        sb.append("        boolean migrateOnly = false;\n");
        sb.append("        for (int i = 0; i < args.length; i++) {\n");
        sb.append("            if (\"--port\".equals(args[i]) && i + 1 < args.length) port = Integer.parseInt(args[++i]);\n");
        sb.append("            if (\"--migrate\".equals(args[i])) migrateOnly = true;\n");
        sb.append("        }\n");
        sb.append("        Db db = openDefaultDb();\n");
        sb.append("        AloftRpcDispatcher rpc = new AloftRpcDispatcher(db);\n");
        sb.append("        rpc.migrateAll();\n");
        sb.append("        if (migrateOnly) {\n");
        sb.append("            System.out.println(\"[\" + APP_NAME + \"] Migrations complete.\");\n");
        sb.append("            if (db != null) db.close();\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        AloftHttpServer server = startServer(port, false, rpc);\n");
        sb.append("        System.out.println(APP_NAME + \" (\" + BACKEND_MODE + \") listening on http://0.0.0.0:\" + server.getHttpLocalPort());\n");
        sb.append("        Runtime.getRuntime().addShutdownHook(new Thread(() -> {\n");
        sb.append("            try { server.stop(); } catch (Exception ignored) { }\n");
        sb.append("            try { if (db != null) db.close(); } catch (Exception ignored) { }\n");
        sb.append("        }));\n");
        sb.append("        Thread.currentThread().join();\n");
        sb.append("    }\n\n");

        sb.append("    public static AloftHttpServer startServer(int httpPort, boolean localhostOnly) throws Exception {\n");
        sb.append("        return startServer(httpPort, localhostOnly, (String) null);\n");
        sb.append("    }\n\n");

        sb.append("    public static AloftHttpServer startServer(int httpPort, boolean localhostOnly, String sqlitePath) throws Exception {\n");
        sb.append("        Db db = openDefaultDb(sqlitePath);\n");
        sb.append("        AloftRpcDispatcher rpc = new AloftRpcDispatcher(db);\n");
        sb.append("        rpc.migrateAll();\n");
        sb.append("        return startServer(httpPort, localhostOnly, rpc);\n");
        sb.append("    }\n\n");

        sb.append("    @SuppressWarnings(\"unchecked\")\n");
        sb.append("    public static AloftHttpServer startServer(int httpPort, boolean localhostOnly, AloftRpcDispatcher rpc) throws Exception {\n");
        sb.append("        FastRouter router = new FastRouter();\n");
        sb.append("        AloftSessionManager sessions = new AloftSessionManager();\n");
        sb.append("        io.extendedweb.aloft.lib.modules.AloftModuleRegistry modules = new io.extendedweb.aloft.lib.modules.AloftModuleLoader().loadAll(null, null);\n");
        sb.append("        sessions.attachModuleRegistry(modules);\n");
        sb.append("        for (var lm : modules.getLoadedModules()) {\n");
        sb.append("            if (lm.module() instanceof io.extendedweb.aloft.server.modules.AloftWebSocketModule wsMod) {\n");
        sb.append("                wsMod.bindToSessionManager(sessions);\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        rpc.attachSessionManager(sessions);\n");
        sb.append("        router.get(\"/health\", (req, res) -> res.json(\"{\\\"status\\\":\\\"ok\\\",\\\"app\\\":\\\"\" + APP_NAME + \"\\\",\\\"mode\\\":\\\"\" + BACKEND_MODE + \"\\\"}\"));\n");
        sb.append("        router.get(\"/__aloft/status\", (req, res) -> res.json(\"{\\\"status\\\":\\\"ok\\\",\\\"aot\\\":true,\\\"app\\\":\\\"\" + APP_NAME + \"\\\",\\\"version\\\":\\\"\" + APP_VERSION + \"\\\",\\\"mode\\\":\\\"\" + BACKEND_MODE + \"\\\",\\\"mobileWeb\\\":\" + MOBILE_WEB + \"}\"));\n");
        sb.append("        router.get(\"/__aloft/capabilities\", (req, res) -> res.json(AloftJson.stringify(Map.of(\"ok\", true, \"capabilities\", modules.describeCapabilities()))));\n");
        sb.append("        for (var rr : modules.getModuleRoutes()) {\n");
        sb.append("            router.route(rr.route().getMethod(), rr.route().getPath(), (req, res) -> {\n");
        sb.append("                try {\n");
        sb.append("                    var mReq = new io.extendedweb.aloft.lib.modules.AloftModuleRoute.RouteRequest(req.method(), req.path(), Map.of(), req.queryParams(), req.bodyBytes(), null, null);\n");
        sb.append("                    var mRes = rr.route().getHandler().handle(mReq, rr.context());\n");
        sb.append("                    if (mRes != null) res.status(mRes.status()).bytes(mRes.body(), mRes.contentType());\n");
        sb.append("                } catch (Exception e) { res.status(500).json(\"{\\\"ok\\\":false}\"); }\n");
        sb.append("            });\n");
        sb.append("        }\n\n");

        // RPC endpoints (session-scoped)
        sb.append("        router.post(\"/__aloft/call/:target/:fn\", (req, res) -> {\n");
        sb.append("            AloftSessionManager.AloftSession sess = sessions.resolveOrCreate(req, res);\n");
        sb.append("            AloftSessionManager.setActiveSession(sess);\n");
        sb.append("            try {\n");
        sb.append("                String body = new String(req.bodyBytes(), StandardCharsets.UTF_8);\n");
        sb.append("                Object parsed = AloftJson.parse(body);\n");
        sb.append("                List<Object> args = parsed instanceof List<?> l ? (List<Object>) l : List.of();\n");
        sb.append("                res.json(rpc.handleCall(req.pathParam(\"target\"), req.pathParam(\"fn\"), args));\n");
        sb.append("            } finally { AloftSessionManager.clearActiveSession(); }\n");
        sb.append("        });\n");
        sb.append("        router.post(\"/__aloft/update/:owner/:fn\", (req, res) -> {\n");
        sb.append("            AloftSessionManager.AloftSession sess = sessions.resolveOrCreate(req, res);\n");
        sb.append("            String body = new String(req.bodyBytes(), StandardCharsets.UTF_8);\n");
        sb.append("            Object parsed = AloftJson.parse(body);\n");
        sb.append("            Map<String, Object> payload = parsed instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();\n");
        sb.append("            res.json(rpc.handleUpdate(req.pathParam(\"owner\"), req.pathParam(\"fn\"), payload, sessions, sess));\n");
        sb.append("        });\n\n");

        if (serveWeb) {
            sb.append("        registerResource(router, DefaultModule.DEFAULT_UI_CSS, DefaultModule.DEFAULT_UI_CSS, \"text/css; charset=utf-8\");\n");
            sb.append("        registerResource(router, DefaultModule.DEFAULT_UI_THEMES_CSS, DefaultModule.DEFAULT_UI_THEMES_CSS, \"text/css; charset=utf-8\");\n");
            sb.append("        registerResource(router, DefaultModule.DEFAULT_UI_JS, DefaultModule.DEFAULT_UI_JS, \"application/javascript; charset=utf-8\");\n");
            sb.append("        registerResource(router, DefaultModule.DEFAULT_FONT_CSS, DefaultModule.DEFAULT_FONT_CSS, \"text/css; charset=utf-8\");\n");
            sb.append("        router.get(JS_ENDPOINT + \"/client.js\", (req, res) -> {\n");
            sb.append("            StringBuilder full = new StringBuilder(readUtf8(\"/static/client.js\"));\n");
            sb.append("            var fallbackCtx = new io.extendedweb.aloft.lib.modules.AloftModuleContext(null, null, Map.of(), modules.getSharedServices(), null);\n");
            sb.append("            for (var asset : modules.getClientAssets()) {\n");
            sb.append("                if (asset.getPlacement() == io.extendedweb.aloft.lib.modules.AloftClientAsset.Placement.INLINE_BUNDLE) {\n");
            sb.append("                    String snippet = asset.render(fallbackCtx);\n");
            sb.append("                    if (snippet != null && !snippet.isBlank()) full.append(\"\\n\").append(snippet).append(\"\\n\");\n");
            sb.append("                }\n");
            sb.append("            }\n");
            sb.append("            res.bytes(full.toString().getBytes(StandardCharsets.UTF_8), \"application/javascript; charset=utf-8\");\n");
            sb.append("        });\n");
            sb.append("        for (var asset : modules.getClientAssets()) {\n");
            sb.append("            if (asset.getMountPath() != null && !asset.getMountPath().isBlank()) {\n");
            sb.append("                var ctx = new io.extendedweb.aloft.lib.modules.AloftModuleContext(null, null, Map.of(), modules.getSharedServices(), null);\n");
            sb.append("                router.get(asset.getMountPath(), (req, res) -> res.bytes(asset.render(ctx).getBytes(StandardCharsets.UTF_8), asset.getType().getMimeType()));\n");
            sb.append("            }\n");
            sb.append("        }\n");
            sb.append("        registerResource(router, \"/__aloft/classes.js\", \"/static/classes.js\", \"application/javascript; charset=utf-8\");\n");
            sb.append("        registerResource(router, \"/__aloft/updates.js\", \"/static/updates.js\", \"application/javascript; charset=utf-8\");\n");
            sb.append("        router.get(STATE_ENDPOINT + \"/manifest\", (req, res) -> {\n");
            sb.append("            Map<String, Object> manifest = new LinkedHashMap<>();\n");
            sb.append("            manifest.put(\"ok\", true);\n");
            sb.append("            manifest.put(\"stateEndpoint\", STATE_ENDPOINT);\n");
            sb.append("            manifest.put(\"jsEndpoint\", JS_ENDPOINT);\n");
            sb.append("            Map<String, Object> routesMeta = new LinkedHashMap<>();\n");
            sb.append("            for (Map.Entry<String, String[]> e : ROUTE_VIEWS.entrySet()) {\n");
            sb.append("                Map<String, Object> rm = new LinkedHashMap<>();\n");
            sb.append("                rm.put(\"page\", e.getValue()[0]);\n");
            sb.append("                rm.put(\"title\", e.getValue()[1]);\n");
            sb.append("                rm.put(\"hash\", e.getValue()[2]);\n");
            sb.append("                routesMeta.put(e.getKey(), rm);\n");
            sb.append("            }\n");
            sb.append("            manifest.put(\"routes\", routesMeta);\n");
            sb.append("            manifest.put(\"components\", COMPONENT_HASHES);\n");
            sb.append("            manifest.put(\"staticVersions\", rpc.getStaticVersions());\n");
            sb.append("            res.json(AloftJson.stringify(manifest));\n");
            sb.append("        });\n");
            sb.append("        router.get(STATE_ENDPOINT, (req, res) -> {\n");
            sb.append("            AloftSessionManager.AloftSession sess = sessions.resolveOrCreate(req, res);\n");
            sb.append("            Map<String, Object> payload = new LinkedHashMap<>();\n");
            sb.append("            String m = req.queryParam(\"mount\");\n");
            sb.append("            if (m != null && !m.isBlank()) payload.put(\"mount\", m);\n");
            sb.append("            String r = req.queryParam(\"route\");\n");
            sb.append("            if (r != null && !r.isBlank()) payload.put(\"route\", r);\n");
            sb.append("            String t = req.queryParam(\"target\");\n");
            sb.append("            if (t != null && !t.isBlank()) payload.put(\"target\", t);\n");
            sb.append("            String h = req.queryParam(\"hash\");\n");
            sb.append("            if (h != null && !h.isBlank()) {\n");
            sb.append("                Map<String, Object> c = new LinkedHashMap<>();\n");
            sb.append("                if (m != null && !m.isBlank()) c.put(\"comp:\" + m, h);\n");
            sb.append("                else c.put(\"route:\" + (r != null ? r : \"/\"), h);\n");
            sb.append("                payload.put(\"cached\", c);\n");
            sb.append("            }\n");
            sb.append("            handleStateRequest(payload, rpc, sessions, sess, req, res);\n");
            sb.append("        });\n");
            sb.append("        router.post(STATE_ENDPOINT, (req, res) -> {\n");
            sb.append("            AloftSessionManager.AloftSession sess = sessions.resolveOrCreate(req, res);\n");
            sb.append("            String body = new String(req.bodyBytes(), StandardCharsets.UTF_8);\n");
            sb.append("            Object parsed = body.isBlank() ? Map.of() : AloftJson.parse(body);\n");
            sb.append("            Map<String, Object> payload = parsed instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();\n");
            sb.append("            handleStateRequest(payload, rpc, sessions, sess, req, res);\n");
            sb.append("        });\n");
            if (mobileWeb || ir.getBuildConfig().getWeb().isPwa()) {
                sb.append("        registerResource(router, \"/manifest.json\", \"/static/manifest.json\", \"application/manifest+json; charset=utf-8\");\n");
                sb.append("        registerResource(router, \"/sw.js\", \"/static/sw.js\", \"application/javascript; charset=utf-8\");\n");
            }
            for (AloftAppIR.RouteIR route : ir.getRoutes()) {
                if (route.getTargetType() == Route.RouteTargetType.PAGE && ir.getPages().containsKey(route.getTargetName())) {
                    String normKey = normalizeRouteKey(route.getPath());
                    sb.append("        router.route(").append(JavaAstEmitter.quote(route.getMethod())).append(", ")
                            .append(JavaAstEmitter.quote(route.getPath())).append(", (req, res) -> {\n");
                    sb.append("            AloftSessionManager.AloftSession sess = sessions.resolveOrCreate(req, res);\n");
                    sb.append("            AloftSessionManager.MiddlewareDecision mw = sessions.checkMiddleware(ROUTE_MIDDLEWARE.get(").append(JavaAstEmitter.quote(normKey)).append("), sess, req);\n");
                    sb.append("            if (!mw.allowed()) {\n");
                    sb.append("                if (mw.redirectTo() != null) { res.redirect(mw.redirectTo()); return; }\n");
                    sb.append("                res.status(mw.statusCode()).text(mw.message() != null ? mw.message() : \"Forbidden\"); return;\n");
                    sb.append("            }\n");
                    sb.append("            String mode = \"dark\".equalsIgnoreCase(req.cookie(")
                            .append(JavaAstEmitter.quote(ir.getTheme().getCookieName())).append(")) ? \"dark\" : ")
                            .append(JavaAstEmitter.quote(ir.getTheme().getDefaultMode())).append(";\n");
                    sb.append("            String tpl = readUtf8(\"/static/page_").append(route.getTargetName()).append(".html\");\n");
                    sb.append("            res.html(tpl.replace(\"__ALOFT_ACTIVE_MODE__\", mode));\n");
                    sb.append("        });\n");
                }
            }
        }

        sb.append("\n        AloftSecurityPolicy.Builder secCfg = AloftSecurityPolicy.builder().disableRateLimit();\n");
        sb.append("        String corsOriginsEnv = System.getenv(\"ALOFT_CORS_ORIGINS\");\n");
        sb.append("        if (corsOriginsEnv != null && !corsOriginsEnv.isBlank()) {\n");
        sb.append("            java.util.Set<String> origins = new java.util.LinkedHashSet<>();\n");
        sb.append("            for (String o : corsOriginsEnv.split(\",\")) { if (!o.isBlank()) origins.add(o.trim()); }\n");
        sb.append("            secCfg.cors(true, origins);\n");
        sb.append("        }\n");
        sb.append("        if (\"true\".equalsIgnoreCase(System.getenv(\"ALOFT_CSRF_ENABLED\"))) {\n");
        sb.append("            secCfg.csrf(true);\n");
        sb.append("        }\n");
        sb.append("        AloftServerConfig.Builder cfg = AloftServerConfig.builder()\n");
        sb.append("                .httpPort(httpPort)\n");
        sb.append("                .localhostOnly(localhostOnly)\n");
        sb.append("                .http2Enabled(true)\n");
        sb.append("                .virtualThreadsEnabled(true)\n");
        sb.append("                .securityPolicy(secCfg.build());\n");
        if (beCfg.isHttps()) {
            sb.append("        int httpsPort = (httpPort == 0) ? 0 : envInt(\"ALOFT_HTTPS_PORT\", ").append(beCfg.getHttpsPort()).append(");\n");
            sb.append("        cfg.httpsPort(httpsPort);\n");
            if (beCfg.isAutoSelfSignedTls() || beCfg.getCertPath().isBlank()) {
                sb.append("        cfg.autoSelfSignedTls(true).tlsHostname(\"localhost\");\n");
            }
        }
        sb.append("        AloftHttpServer httpServer = new AloftHttpServer(cfg.build(), router);\n");
        sb.append("        for (var t : modules.getTransports()) {\n");
        sb.append("            if (t.supportsServerPush() && t.getEndpointPath() != null && !t.getEndpointPath().isBlank()) {\n");
        sb.append("                httpServer.mountWebSocket(t.getEndpointPath(), t, sessions);\n");
        sb.append("            }\n");
        sb.append("        }\n");
        sb.append("        modules.startAll();\n");
        sb.append("        return httpServer.start();\n");
        sb.append("    }\n\n");

        sb.append("    @SuppressWarnings(\"unchecked\")\n");
        sb.append("    private static void handleStateRequest(Map<String, Object> payload, AloftRpcDispatcher rpc, AloftSessionManager sessions, AloftSessionManager.AloftSession sess, io.extendedweb.aloft.server.base.http.engine.AloftHttpRequest req, io.extendedweb.aloft.server.base.http.engine.AloftHttpResponse res) {\n");
        sb.append("        Map<String, Object> out = new LinkedHashMap<>();\n");
        sb.append("        Map<String, Object> cached = payload != null && payload.get(\"cached\") instanceof Map<?, ?> cm ? (Map<String, Object>) cm : Map.of();\n");
        sb.append("        Map<String, Object> clientState = payload != null && payload.get(\"state\") instanceof Map<?, ?> sm ? (Map<String, Object>) sm : Map.of();\n");
        sb.append("        Map<String, Object> clientVersions = payload != null && payload.get(\"staticVersions\") instanceof Map<?, ?> vm ? (Map<String, Object>) vm : Map.of();\n");
        sb.append("        Map<String, Object> staticSync = sessions.buildSessionStaticSync(sess, rpc.getModels(), clientVersions);\n");
        sb.append("        String mountComp = payload != null && payload.get(\"mount\") != null ? String.valueOf(payload.get(\"mount\")).trim() : \"\";\n");
        sb.append("        if (!mountComp.isEmpty()) {\n");
        sb.append("            String hash = COMPONENT_HASHES.get(mountComp);\n");
        sb.append("            if (hash == null) {\n");
        sb.append("                out.put(\"ok\", false);\n");
        sb.append("                out.put(\"error\", \"Unknown component: \" + mountComp);\n");
        sb.append("                res.status(404).json(AloftJson.stringify(out));\n");
        sb.append("                return;\n");
        sb.append("            }\n");
        sb.append("            String target = payload.get(\"target\") != null ? String.valueOf(payload.get(\"target\")) : \"#aloft-app\";\n");
        sb.append("            boolean hit = hash.equals(String.valueOf(cached.get(\"comp:\" + mountComp)));\n");
        sb.append("            out.put(\"ok\", true);\n");
        sb.append("            out.put(\"component\", mountComp);\n");
        sb.append("            out.put(\"target\", target);\n");
        sb.append("            out.put(\"hash\", hash);\n");
        sb.append("            out.put(\"cacheHit\", hit);\n");
        sb.append("            if (!hit) out.put(\"html\", readUtf8(\"/static/comp_\" + mountComp + \".html\"));\n");
        sb.append("            out.put(\"state\", clientState);\n");
        sb.append("            out.put(\"authenticated\", sess != null && sess.isAuthenticated());\n");
        sb.append("            out.putAll(staticSync);\n");
        sb.append("            res.json(AloftJson.stringify(out));\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        String rawRoute = payload != null && payload.get(\"route\") != null ? String.valueOf(payload.get(\"route\")).trim() : \"/\";\n");
        sb.append("        String normRoute = rawRoute.isEmpty() ? \"/\" : (rawRoute.startsWith(\"/\") ? rawRoute : \"/\" + rawRoute);\n");
        sb.append("        if (normRoute.length() > 1 && normRoute.endsWith(\"/\")) normRoute = normRoute.substring(0, normRoute.length() - 1);\n");
        sb.append("        AloftSessionManager.MiddlewareDecision mw = sessions.checkMiddleware(ROUTE_MIDDLEWARE.get(normRoute), sess, req);\n");
        sb.append("        if (!mw.allowed()) {\n");
        sb.append("            out.put(\"ok\", false);\n");
        sb.append("            out.put(\"error\", mw.message() != null ? mw.message() : \"Unauthorized\");\n");
        sb.append("            if (mw.redirectTo() != null) out.put(\"redirect\", mw.redirectTo());\n");
        sb.append("            res.status(mw.statusCode()).json(AloftJson.stringify(out));\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        String[] view = ROUTE_VIEWS.get(normRoute);\n");
        sb.append("        if (view == null) {\n");
        sb.append("            out.put(\"ok\", false);\n");
        sb.append("            out.put(\"error\", \"Unknown route: \" + normRoute);\n");
        sb.append("            res.status(404).json(AloftJson.stringify(out));\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        String pageName = view[0];\n");
        sb.append("        String title = view[1];\n");
        sb.append("        String hash = view[2];\n");
        sb.append("        boolean hit = hash.equals(String.valueOf(cached.get(\"route:\" + normRoute)));\n");
        sb.append("        out.put(\"ok\", true);\n");
        sb.append("        out.put(\"route\", normRoute);\n");
        sb.append("        out.put(\"page\", pageName);\n");
        sb.append("        out.put(\"title\", title);\n");
        sb.append("        out.put(\"hash\", hash);\n");
        sb.append("        out.put(\"cacheHit\", hit);\n");
        sb.append("        if (!hit) out.put(\"html\", readUtf8(\"/static/body_\" + pageName + \".html\"));\n");
        sb.append("        out.put(\"state\", clientState);\n");
        sb.append("        out.put(\"authenticated\", sess != null && sess.isAuthenticated());\n");
        sb.append("        out.putAll(staticSync);\n");
        sb.append("        res.json(AloftJson.stringify(out));\n");
        sb.append("    }\n\n");

        sb.append("    private static Db openDefaultDb() {\n");
        sb.append("        return openDefaultDb(null);\n");
        sb.append("    }\n\n");

        sb.append("    private static Db openDefaultDb(String explicitSqlitePath) {\n");
        sb.append("        String sqlitePath = explicitSqlitePath;\n");
        sb.append("        if (sqlitePath == null || sqlitePath.isBlank()) sqlitePath = System.getenv(\"ALOFT_SQLITE_PATH\");\n");
        sb.append("        if (sqlitePath == null || sqlitePath.isBlank()) sqlitePath = \"aloft-app.sqlite\";\n");
        sb.append("        return new Db(new DbConnectionSqlLiteDetails(sqlitePath));\n");
        sb.append("    }\n\n");

        sb.append("    private static void registerResource(FastRouter router, String url, String resource, String contentType) {\n");
        sb.append("        byte[] bytes = readBytes(resource);\n");
        sb.append("        if (bytes != null) router.get(url, (req, res) -> res.bytes(bytes, contentType));\n");
        sb.append("    }\n\n");

        sb.append("    private static byte[] readBytes(String resource) {\n");
        sb.append("        try (InputStream is = AloftApplication.class.getResourceAsStream(resource)) {\n");
        sb.append("            return is == null ? null : is.readAllBytes();\n");
        sb.append("        } catch (Exception e) { return null; }\n");
        sb.append("    }\n\n");

        sb.append("    private static String readUtf8(String resource) {\n");
        sb.append("        byte[] b = readBytes(resource);\n");
        sb.append("        return b == null ? \"\" : new String(b, StandardCharsets.UTF_8);\n");
        sb.append("    }\n\n");

        sb.append("    private static int envInt(String key, int def) {\n");
        sb.append("        String v = System.getenv(key);\n");
        sb.append("        if (v == null || v.isBlank()) return def;\n");
        sb.append("        try { return Integer.parseInt(v.trim()); } catch (Exception e) { return def; }\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private record RenderedFragment(String bodyHtml, String componentCss) {}

    private static RenderedFragment renderPageBodyFragment(AloftAppIR ir, AloftAppIR.PageIR pageIr) {
        AloftTheme theme = ir.getRuntimeTheme();
        _AloftPage page = pageIr.getSource().getCompilerPage("/");
        StringBuilder body = new StringBuilder();
        String componentCss = "";
        if (page != null && page.root() != null) {
            MountableComponent root = page.root();
            HtmlElement el = root.html(theme, null);
            if (el != null) body.append(el.getHtml());
            AloftStyleCss css = root.appendCss(new AloftStyleCss());
            if (css != null) componentCss = css.css("");
        }
        return new RenderedFragment(body.toString(), componentCss);
    }

    private static String renderComponentFragment(AloftAppIR ir, AloftAppIR.ComponentIR compIr) {
        AloftTheme theme = ir.getRuntimeTheme();
        AloftComponent comp = compIr.getSource() != null ? compIr.getSource().getMountComponent() : null;
        if (comp == null) return "";
        HtmlElement el = comp.html(theme, null);
        return el != null ? el.getHtml() : "";
    }

    private static String buildStaticPageHtml(AloftAppIR ir, AloftAppIR.PageIR pageIr, String primaryRoute,
                                              String bodyHtml, String componentCss, String bodyHash, boolean mobileWeb) {
        AloftTheme theme = ir.getRuntimeTheme();
        RoutesConfig ep = ir.getEndpoints();
        String jsEp = normalizeEndpoint(ep != null ? ep.javascript() : null, "/js");
        String viewport = mobileWeb
                ? "width=device-width, initial-scale=1.0, viewport-fit=cover"
                : "width=device-width, initial-scale=1.0";
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n<html lang=\"en\" data-theme=\"__ALOFT_ACTIVE_MODE__\">\n<head>\n");
        html.append("  <meta charset=\"utf-8\">\n");
        html.append("  <meta name=\"viewport\" content=\"").append(viewport).append("\">\n");
        html.append("  <title>").append(escapeHtml(pageIr.getTitle())).append("</title>\n");
        if (mobileWeb || ir.getBuildConfig().getWeb().isPwa()) {
            html.append("  <link rel=\"manifest\" href=\"/manifest.json\">\n");
            html.append("  <meta name=\"theme-color\" content=\"").append(ir.getBuildConfig().getWeb().getThemeColor()).append("\">\n");
            html.append("  <meta name=\"apple-mobile-web-app-capable\" content=\"yes\">\n");
        }
        html.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_UI_CSS).append("\">\n");
        html.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_UI_THEMES_CSS).append("\">\n");
        html.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_FONT_CSS).append("\">\n");
        String rootCss = theme != null && theme.getRootCss() != null ? theme.getRootCss() : "";
        html.append("  <style>\n").append(rootCss).append("\n").append(componentCss);
        if (mobileWeb) {
            html.append("\nbody { padding: env(safe-area-inset-top) env(safe-area-inset-right) env(safe-area-inset-bottom) env(safe-area-inset-left); -webkit-tap-highlight-color: transparent; }\n");
        }
        html.append("  </style>\n");
        html.append("  <script>window.__aloftEndpoints=").append(buildEndpointsJson(ep)).append(";</script>\n");
        html.append("</head>\n<body class=\"min-h-screen bg-gray-1 text-gray-12 antialiased\">\n");
        html.append("<div id=\"aloft-app\" data-aloft-page=\"").append(escapeHtml(pageIr.getName()))
                .append("\" data-aloft-route=\"").append(escapeHtml(primaryRoute))
                .append("\" data-aloft-hash=\"").append(escapeHtml(bodyHash)).append("\">\n");
        html.append(bodyHtml).append("\n");
        html.append("</div>\n");
        html.append("  <script src=\"").append(DefaultModule.DEFAULT_UI_JS).append("\"></script>\n");
        html.append("  <script src=\"").append(jsEp).append("/client.js\"></script>\n");
        html.append("  <script src=\"/__aloft/classes.js\"></script>\n");
        html.append("  <script src=\"/__aloft/updates.js\"></script>\n");
        if (mobileWeb || ir.getBuildConfig().getWeb().isPwa()) {
            html.append("  <script>if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(()=>{});</script>\n");
        }
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    private static String buildEndpointsJson(RoutesConfig ep) {
        String api = normalizeEndpoint(ep != null ? ep.api() : null, "/ajax");
        String pub = normalizeEndpoint(ep != null ? ep.publicApi() : null, "/api");
        String state = normalizeEndpoint(ep != null ? ep.state() : null, "/state");
        String js = normalizeEndpoint(ep != null ? ep.javascript() : null, "/js");
        String css = normalizeEndpoint(ep != null ? ep.stylesheets() : null, "/css");
        String img = normalizeEndpoint(ep != null ? ep.images() : null, "/image");
        String files = normalizeEndpoint(ep != null ? ep.files() : null, "/attachments");
        return "{\"api\":" + JavaAstEmitter.quote(api)
                + ",\"public\":" + JavaAstEmitter.quote(pub)
                + ",\"state\":" + JavaAstEmitter.quote(state)
                + ",\"javascript\":" + JavaAstEmitter.quote(js)
                + ",\"stylesheets\":" + JavaAstEmitter.quote(css)
                + ",\"images\":" + JavaAstEmitter.quote(img)
                + ",\"files\":" + JavaAstEmitter.quote(files) + "}";
    }

    private static String normalizeEndpoint(String raw, String fallback) {
        String s = (raw == null || raw.isBlank()) ? fallback : raw.trim();
        if (!s.startsWith("/")) s = "/" + s;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String normalizeRouteKey(String raw) {
        if (raw == null || raw.isBlank() || "/".equals(raw)) return "/";
        String s = raw.trim();
        if (!s.startsWith("/")) s = "/" + s;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String shortSha256(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8 && i < dig.length; i++) {
                hex.append(String.format("%02x", dig[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(content == null ? 0 : content.hashCode());
        }
    }

    private static String readClasspathUtf8(String path) {
        try (InputStream is = JavaBackendEmitter.class.getResourceAsStream(path)) {
            return is == null ? "" : new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static String buildPwaManifest(AloftAppIR ir) {
        BuildConfig.WebTargetConfig web = ir.getBuildConfig().getWeb();
        String shortName = web.getShortName().isBlank() ? ir.getDisplayName() : web.getShortName();
        return """
                {
                  "name": "%s",
                  "short_name": "%s",
                  "start_url": "/",
                  "display": "standalone",
                  "background_color": "%s",
                  "theme_color": "%s"
                }
                """.formatted(
                ir.getDisplayName(),
                shortName,
                ir.getTheme().getLightPalette().getOrDefault("base100", "#ffffff"),
                web.getThemeColor()
        );
    }

    private static String buildServiceWorker(AloftAppIR ir) {
        return """
                const CACHE_NAME = 'aloft-%s-%s';
                self.addEventListener('install', (e) => self.skipWaiting());
                self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));
                self.addEventListener('fetch', (e) => {
                  if (e.request.method !== 'GET') return;
                  e.respondWith(fetch(e.request).catch(() => caches.match(e.request)));
                });
                """.formatted(ir.getProjectId().toLowerCase(Locale.ROOT), ir.getVersion());
    }

    private static String quoteList(List<String> items) {
        List<String> q = new ArrayList<>();
        for (String s : items) q.add(JavaAstEmitter.quote(s));
        return String.join(", ", q);
    }

    private static String escapeHtml(String raw) {
        return raw == null ? "" : raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static Path write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }
}
