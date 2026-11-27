package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.elements.types.SlotAloftElement;
import io.extendedweb.aloft.lib.lang.supporting.MountableComponent;
import io.extendedweb.aloft.lib.lang.types.t.StringT;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.*;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiled representation of a {@code ::page Name [through mw1, mw2] { ... }} declaration.
 *
 * <p>Supported properties:
 * <ul>
 *   <li>{@code title}: HTML document title (defaults to the page identifier)</li>
 *   <li>{@code child} / {@code mount} / {@code component}: root component/element tree</li>
 *   <li>{@code favicon}: path or URL to the page favicon</li>
 *   <li>{@code theme}: optional theme override name</li>
 *   <li>{@code layout}: optional layout component name</li>
 *   <li>{@code description}, {@code charset}, {@code viewport}: shorthand metadata entries</li>
 *   <li>{@code meta}: object literal of additional {@code <meta>} key-value pairs</li>
 * </ul>
 * Also parses page-scoped state variables, {@code slot}, {@code update}, {@code callable},
 * {@code CallableName::callable}, and helper functions.
 */
public class PageAloftObject extends ComponentAloftObject {

    private AloftComponent mount;
    private AloftComponentNode mountNode;
    private String title;
    private String favicon;
    private String themeName;
    private String layoutName;
    private Map<String, String> meta;
    private List<String> middlewareNames;

    public PageAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static PageAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.PageContext pageCtx = root.get(index).page();
        if (!__.isset(pageCtx)) return null;
        return new PageAloftObject(pageCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) {
        properties.add(new AloftObjectProperty("child", new BuiltComponentContainerT(), register, false));
        properties.add(new AloftObjectProperty("title", new StringT(), register, false));
    }

    @Override
    public boolean allowsWildcardProperties() {
        return false;
    }

    @Override
    public String namedVar() {
        return "var_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.mount = null;
        this.title = getName();
        this.favicon = null;
        this.themeName = null;
        this.layoutName = null;
        this.meta = new LinkedHashMap<>();
        this.middlewareNames = new ArrayList<>();

        if (ctx instanceof AloftParser.PageContext pageCtx && __.isset(pageCtx.middleware_list())) {
            for (AloftParser.Var_nameContext mw : pageCtx.middleware_list().var_name()) {
                this.middlewareNames.add(mw.getText());
            }
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseProperties(syntax, register);

        if (this.layoutName != null && !register.getComponentsRegister().exists(this.layoutName)) {
            new ContextContainer(ctx, file).e(
                    "Page '" + getName() + "' references unknown layout component '" + this.layoutName + "'.",
                    CompilerException.ExceptionType.CRITICAL
            );
        }

        attachCallableFunctions(register);
        register.registerPage(this, new ContextContainer(ctx, file));
        register.register(PageAloftObject.class, this, new ContextContainer(ctx, file));
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        Set<String> seen = new LinkedHashSet<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            if (__.isset(stmt.STATEMENT_END())) continue;
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) continue;

            String propName = pCtx.property_name().getText();
            AloftParser.Property_valueContext valCtx = pCtx.property_value();
            ContextContainer errCtx = new ContextContainer(pCtx, file);

            String canonicalKey = switch (propName) {
                case "child", "mount", "component" -> "child";
                default -> propName;
            };
            if (!seen.add(canonicalKey)) {
                errCtx.e("Duplicate property '" + propName + "' in ::page " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                continue;
            }

            switch (propName) {
                case "title" -> this.title = requireScalar(valCtx, errCtx, "title");
                case "favicon" -> this.favicon = requirePathOrScalar(valCtx, errCtx, "favicon");
                case "theme" -> this.themeName = requireScalar(valCtx, errCtx, "theme");
                case "layout" -> this.layoutName = requireScalar(valCtx, errCtx, "layout");
                case "description" -> this.meta.put("description", requireScalar(valCtx, errCtx, "description"));
                case "charset" -> this.meta.put("charset", requireScalar(valCtx, errCtx, "charset"));
                case "viewport" -> this.meta.put("viewport", requireScalar(valCtx, errCtx, "viewport"));
                case "meta" -> parseMetaObject(valCtx, errCtx);
                case "child", "mount", "component" -> {
                    if (!__.isset(valCtx.component_tree())) {
                        errCtx.e("Property '" + propName + "' in ::page " + getName() + " must be a component/element tree.",
                                CompilerException.ExceptionType.CRITICAL);
                        continue;
                    }
                    AloftComponentBuilder builder = (AloftComponentBuilder) new BuiltComponentContainerT()
                            .value(new ContextContainer(valCtx.component_tree(), file), register, variables);
                    this.mountNode = builder.getRootNode();
                    this.mount = builder.get(register);
                }
                default -> errCtx.e(
                        "Unknown property '" + propName + "' in ::page " + getName() + ".",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }
    }

    private void parseMetaObject(AloftParser.Property_valueContext valCtx, ContextContainer errCtx) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property 'meta' in ::page " + getName() + " must be an object literal.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = __.isset(entry.property_name()) ? entry.property_name().getText() : unquote(entry.string().getText());
            String val = requireScalar(entry.property_value(), new ContextContainer(entry, file), "meta." + key);
            this.meta.put(key, val);
        }
    }

    public String getTitle() { return title; }
    public String getFavicon() { return favicon; }
    public String getThemeName() { return themeName; }
    public String getLayoutName() { return layoutName; }
    public Map<String, String> getMeta() { return Collections.unmodifiableMap(meta); }
    public List<String> getMiddlewareNames() { return Collections.unmodifiableList(middlewareNames); }

    @Override
    public AloftComponent getMountComponent() { return mount; }

    public AloftComponentNode getMountNode() { return mountNode; }

    public ThemeAloftObject getResolvedTheme() {
        if (themeName == null || register == null) return null;
        return register.getTheme(themeName);
    }

    public _AloftPage getCompilerPage() {
        return getCompilerPage("/");
    }

    public _AloftPage getCompilerPage(String routePath) {
        final AloftComponent effectiveRoot = wrapWithLayoutIfDeclared(this.mount);
        return new _AloftPage(
                this.favicon,
                this.title,
                routePath == null ? "/" : routePath,
                this.themeName,
                this.layoutName,
                this.meta,
                this.middlewareNames
        ) {
            @Override
            protected MountableComponent buildTree() {
                return page(effectiveRoot);
            }
        };
    }

    private AloftComponent wrapWithLayoutIfDeclared(AloftComponent pageChild) {
        if (this.layoutName == null || this.layoutName.isBlank() || this.register == null) {
            return pageChild;
        }
        AloftComponentClass layoutClass = this.register.getComponentsRegister().get(this.layoutName);
        if (layoutClass == null) {
            return pageChild;
        }
        final AloftComponent layoutInstance = layoutClass.newComponentInstance();
        if (layoutInstance == null) {
            return pageChild;
        }
        final String declaredLayout = this.layoutName;
        AloftComponent wrapper = new AloftComponent() {
            @Override
            public String getName() {
                return "__layout_" + declaredLayout + "__";
            }

            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                HtmlElement layoutHtml = layoutInstance.html(theme, mapper);
                HtmlElement contentHtml = pageChild != null ? pageChild.html(theme, mapper) : null;
                if (layoutHtml == null) return contentHtml;
                if (contentHtml == null) return layoutHtml;

                if (isSlotElement(layoutHtml)) {
                    return contentHtml;
                }
                boolean replaced = replaceFirstSlot(layoutHtml, contentHtml);
                if (!replaced) {
                    layoutHtml.addChild(contentHtml);
                }
                return layoutHtml;
            }
        };
        wrapper.addChild(layoutInstance);
        if (pageChild != null) {
            wrapper.addChild(pageChild);
        }
        return wrapper;
    }

    private static boolean isSlotElement(HtmlElement el) {
        return el != null && el.hasAttribute(SlotAloftElement.SLOT_ATTR);
    }

    private static boolean replaceFirstSlot(HtmlElement parent, HtmlElement replacement) {
        if (parent == null) return false;
        ArrayList<HtmlElement> kids = parent.getChildren();
        for (int i = 0; i < kids.size(); i++) {
            HtmlElement child = kids.get(i);
            if (isSlotElement(child)) {
                kids.set(i, replacement);
                return true;
            }
            if (replaceFirstSlot(child, replacement)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ArrayList<String> imports() {
        ArrayList<String> imports = new ArrayList<>();
        imports.add("io.extendedweb.aloft.lib._AloftPage");
        imports.add("io.extendedweb.aloft.lib.lang.supporting.MountableComponent");
        return imports;
    }

    @Override
    public String extendsClassName() {
        return "_AloftPage";
    }

    @Override
    public String[] constructorArgs() {
        String fav = favicon == null ? "null" : "\"" + escape(favicon) + "\"";
        String ttl = title == null ? "null" : "\"" + escape(title) + "\"";
        return new String[]{fav, ttl, "\"/\""};
    }

    public static String getMethod() { return "page"; }
    public static Class<?> getContextClass() { return AloftParser.PageContext.class; }
    public static Class<?> getObjectClass() { return _AloftPage.class; }

    private static String requirePathOrScalar(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        if (__.isset(valCtx.path())) return valCtx.path().getText();
        return requireScalar(valCtx, errCtx, propName);
    }

    private static String requireScalar(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        String val = extractScalar(valCtx);
        if (val == null || val.isBlank()) {
            errCtx.e("Property '" + propName + "' expects a scalar value.", CompilerException.ExceptionType.CRITICAL);
            return "";
        }
        return val;
    }

    private static String extractScalar(AloftParser.Property_valueContext valCtx) {
        if (!__.isset(valCtx)) return null;
        if (__.isset(valCtx.DEFAULT_KEYWORD())) return valCtx.DEFAULT_KEYWORD().getText();
        if (__.isset(valCtx.path())) return valCtx.path().getText();
        if (__.isset(valCtx.expression()) && valCtx.expression() instanceof AloftParser.PrimaryExprContext p) {
            AloftParser.PrimaryContext primary = p.primary();
            if (__.isset(primary.literal())) {
                if (__.isset(primary.literal().string())) return unquote(primary.literal().string().getText());
                return primary.literal().getText();
            }
            if (__.isset(primary.html_element())) return primary.html_element().getText();
            if (__.isset(primary.var_name())) return primary.var_name().getText();
        }
        return null;
    }

    private static String unquote(String raw) {
        if (raw == null || raw.length() < 2) return raw;
        char first = raw.charAt(0);
        char last = raw.charAt(raw.length() - 1);
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
