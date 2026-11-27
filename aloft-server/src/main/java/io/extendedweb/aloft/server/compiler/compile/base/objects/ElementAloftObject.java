package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib._AloftElement;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.*;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiled representation of a custom {@code element Name [extends Base] { ... }} declaration.
 *
 * <p>Supported properties:
 * <ul>
 *   <li>{@code tag}: HTML tag name (defaults to {@code "div"})</li>
 *   <li>{@code struct} / {@code mount} / {@code child}: optional composed child element/component tree</li>
 *   <li>{@code style}: object literal of CSS property-value pairs</li>
 *   <li>{@code attrs} / {@code attributes}: object literal of HTML attributes</li>
 *   <li>{@code classes}: string or array of CSS class names</li>
 *   <li>{@code subclasses}: string or array of StyleModule subclass keys</li>
 *   <li>{@code acceptsChild}: boolean indicating whether this element accepts a child</li>
 *   <li>{@code theme}: optional theme identifier override</li>
 * </ul>
 */
public class ElementAloftObject extends AloftObject {

    private String extendsElementName;
    private String tag;
    private String themeName;
    private boolean acceptsChild;
    private Map<String, String> styles;
    private Map<String, String> attributes;
    private List<String> cssClasses;
    private List<String> subclasses;
    private List<AloftElementActions> actions;
    private List<AloftElementListeners> listeners;
    private AloftComponent structComponent;
    private AloftElement runtimeElement;

    public ElementAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ElementAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.ElementContext elementCtx = root.get(index).element();
        if (!__.isset(elementCtx)) return null;
        return new ElementAloftObject(elementCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) {
        properties.add(new AloftObjectProperty("struct", new BuiltComponentContainerT(), register, false));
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
        this.extendsElementName = null;
        this.tag = "div";
        this.themeName = null;
        this.acceptsChild = false;
        this.styles = new LinkedHashMap<>();
        this.attributes = new LinkedHashMap<>();
        this.cssClasses = new ArrayList<>();
        this.subclasses = new ArrayList<>();
        this.actions = new ArrayList<>();
        this.listeners = new ArrayList<>();
        this.structComponent = null;

        AloftParser.ElementContext elCtx = (AloftParser.ElementContext) ctx;
        if (elCtx.var_name().size() > 1) {
            this.extendsElementName = elCtx.var_name(1).getText();
            if (this.extendsElementName.equals(getName())) {
                new ContextContainer(elCtx, file).e(
                        "Element '" + getName() + "' cannot extend itself.",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
            inheritParent(this.extendsElementName, register, new ContextContainer(elCtx, file));
        }

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseProperties(syntax, register);

        if (this.acceptsChild) {
            ensureChildVariables();
        }

        this.runtimeElement = createRuntimeElement();

        register.registerElement(this, new ContextContainer(ctx, file));
        register.register(ElementAloftObject.class, this, new ContextContainer(ctx, file));
        register.getComponentsRegister().register(getName(), new AloftComponentClass(this::createRuntimeElement, this.variables));
    }

    private void ensureChildVariables() {
        ArrayList<AloftVariable> current = variables.get() == null ? new ArrayList<>() : new ArrayList<>(variables.get());
        boolean hasChild = current.stream().anyMatch(v -> "child".equals(v.getIdentifier()));
        boolean hasChildren = current.stream().anyMatch(v -> "children".equals(v.getIdentifier()));
        if (!hasChild) {
            current.add(new AloftVariable(AloftAccess.AloftAccessType.PUBLIC, "child",
                    io.extendedweb.aloft.lib.lang.types.base.T.child(),
                    io.extendedweb.aloft.lib.lang.types.base.V.unset(), true, getName()));
        }
        if (!hasChildren) {
            current.add(new AloftVariable(AloftAccess.AloftAccessType.PUBLIC, "children",
                    io.extendedweb.aloft.lib.lang.types.base.T.dynamic(),
                    io.extendedweb.aloft.lib.lang.types.base.V.unset(), true, getName()));
        }
        variables.set(current);
    }

    private void inheritParent(String parentName, CompiledObjectsRegister register, ContextContainer errCtx) throws CompilerException {
        ElementAloftObject customParent = register.getElement(parentName);
        if (customParent != null) {
            this.tag = customParent.tag;
            this.themeName = customParent.themeName;
            this.acceptsChild = customParent.acceptsChild;
            this.styles.putAll(customParent.styles);
            this.attributes.putAll(customParent.attributes);
            this.cssClasses.addAll(customParent.cssClasses);
            this.subclasses.addAll(customParent.subclasses);
            this.actions.addAll(customParent.actions);
            this.listeners.addAll(customParent.listeners);
            copyParentVariables(customParent.getDeclaredVariables());
            return;
        }
        AloftComponentClass builtIn = register.getComponentsRegister().get(parentName);
        if (builtIn != null) {
            copyParentVariables(builtIn.getVariables());
            return;
        }
        errCtx.e("Element '" + getName() + "' extends unknown element '" + parentName + "'.",
                CompilerException.ExceptionType.CRITICAL);
    }

    private void copyParentVariables(List<AloftVariable> parentVars) {
        if (parentVars == null || parentVars.isEmpty()) return;
        ArrayList<AloftVariable> current = variables.get() == null ? new ArrayList<>() : new ArrayList<>(variables.get());
        for (AloftVariable v : parentVars) {
            current.add(new AloftVariable(v.getAccess(), v.getIdentifier(), v.getType(), v.value(), v.isScoped(), getName()));
        }
        variables.set(current);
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

            if (!seen.add(propName)) {
                errCtx.e("Duplicate property '" + propName + "' in element " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                continue;
            }

            switch (propName) {
                case "tag" -> this.tag = requireScalar(valCtx, errCtx, "tag");
                case "theme" -> this.themeName = requireScalar(valCtx, errCtx, "theme");
                case "acceptsChild" -> this.acceptsChild = Boolean.parseBoolean(requireScalar(valCtx, errCtx, "acceptsChild"));
                case "style" -> parseStringMap(valCtx, errCtx, "style", this.styles);
                case "attrs", "attributes" -> parseStringMap(valCtx, errCtx, propName, this.attributes);
                case "classes" -> this.cssClasses.addAll(extractStringList(valCtx, errCtx, "classes"));
                case "subclasses" -> this.subclasses.addAll(extractStringList(valCtx, errCtx, "subclasses"));
                case "actions" -> {
                    for (String name : extractStringList(valCtx, errCtx, "actions")) {
                        AloftElementActions act = AloftElementActions.fromName(name);
                        if (act == null) {
                            errCtx.e("Unknown element action '" + name + "' in element " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                        } else if (!this.actions.contains(act)) {
                            this.actions.add(act);
                        }
                    }
                }
                case "listeners" -> {
                    for (String name : extractStringList(valCtx, errCtx, "listeners")) {
                        AloftElementListeners lis = AloftElementListeners.fromName(name);
                        if (lis == null) {
                            errCtx.e("Unknown element listener '" + name + "' in element " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                        } else if (!this.listeners.contains(lis)) {
                            this.listeners.add(lis);
                        }
                    }
                }
                case "struct", "mount", "child" -> {
                    if (!__.isset(valCtx.component_tree())) {
                        errCtx.e("Property '" + propName + "' in element " + getName() + " must be a component/element tree.",
                                CompilerException.ExceptionType.CRITICAL);
                        continue;
                    }
                    AloftComponentBuilder builder = new AloftComponentBuilder(
                            new ContextContainer(valCtx.component_tree(), file),
                            register,
                            variables
                    );
                    this.structComponent = builder.get(register);
                }
                default -> errCtx.e(
                        "Unknown property '" + propName + "' in element " + getName() + ".",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }
    }

    private AloftElement createRuntimeElement() {
        final String elementName = getName();
        final String resolvedTag = this.tag;
        final boolean childAllowed = this.acceptsChild;
        final Map<String, String> resolvedStyles = new LinkedHashMap<>(this.styles);
        final Map<String, String> resolvedAttrs = new LinkedHashMap<>(this.attributes);
        final List<String> resolvedClasses = new ArrayList<>(this.cssClasses);
        final List<String> resolvedSubclasses = new ArrayList<>(this.subclasses);
        final AloftElementActions[] resolvedActions = this.actions.toArray(new AloftElementActions[0]);
        final AloftElementListeners[] resolvedListeners = this.listeners.toArray(new AloftElementListeners[0]);
        final AloftComponent composed = this.structComponent;
        final List<AloftVariable> declared = getDeclaredVariables();

        AloftElement el = new AloftElement() {
            @Override
            public AloftElementActions[] elementActions() { return resolvedActions.clone(); }

            @Override
            public AloftElementListeners[] elementListeners() { return resolvedListeners.clone(); }

            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                HtmlElement root = createElement(resolvedTag);
                for (String cls : resolvedClasses) {
                    root.addAttribute("class", cls);
                }
                for (Map.Entry<String, String> attr : resolvedAttrs.entrySet()) {
                    root.addAttribute(attr.getKey(), attr.getValue());
                }
                // Bind common HTML attribute props & text content from declared element variables
                for (AloftVariable v : declared) {
                    String prop = v.getIdentifier();
                    Object val = var(prop);
                    if (val == null) continue;
                    String strVal = String.valueOf(val);
                    if ("text".equals(prop)) {
                        root.addChild(new io.extendedweb.aloft.lib.html.elements.types.Content(strVal));
                    } else if ("className".equals(prop)) {
                        for (String token : strVal.trim().split("\\s+")) {
                            if (!token.isBlank()) root.addAttribute("class", token);
                        }
                    } else if (isHtmlAttributeProp(prop)) {
                        root.addAttribute(prop, strVal);
                    }
                }
                if (theme != null) {
                    Map<String, String> themeDefaults = theme.getElementDefaults(elementName);
                    for (Map.Entry<String, String> def : themeDefaults.entrySet()) {
                        addStyle(def.getKey(), def.getValue());
                    }
                }
                for (Map.Entry<String, String> st : resolvedStyles.entrySet()) {
                    addStyle(st.getKey(), st.getValue());
                }
                if (theme != null) {
                    applyStyle(root, theme);
                }
                if (composed != null) {
                    root.addChild(composed.html(theme, mapper));
                }
                Object childVal = child();
                if (childVal instanceof io.extendedweb.aloft.lib.lang.types.v.AloftComponentV compV
                        && compV.get() instanceof AloftComponent comp) {
                    root.addChild(comp.html(theme, mapper));
                }
                addAll(root, theme, mapper);
                return root;
            }

            @Override
            protected String name() { return elementName; }

            @Override
            public String getComponentName() { return elementName; }

            @Override
            protected boolean acceptsIterator() { return false; }

            @Override
            protected boolean acceptsBuilder() { return false; }

            @Override
            protected boolean requiresBuilder() { return false; }

            @Override
            protected boolean isExtensible() { return false; }

            @Override
            protected boolean acceptsChild() { return childAllowed; }

            @Override
            protected void setupProperties(AloftObjectProperties props) { }

            @Override
            public AloftObjectProperties getProperties() {
                AloftObjectProperties props = new AloftObjectProperties();
                for (AloftVariable v : declared) {
                    props.put(v.getIdentifier(), v.getType(), v.isRequired());
                }
                return props;
            }
        };
        for (String sub : resolvedSubclasses) {
            el.addSubclass(sub);
        }
        el.refresh();
        return el;
    }

    public _AloftElement buildElement() {
        final AloftElementActions[] resolvedActions = this.actions.toArray(new AloftElementActions[0]);
        final AloftElementListeners[] resolvedListeners = this.listeners.toArray(new AloftElementListeners[0]);
        final String uid = this.runtimeElement != null ? this.runtimeElement.valueUid() : getName();
        return new _AloftElement() {
            @Override
            public AloftElement build(HashMap<String, Object> vars) {
                AloftElement built = createRuntimeElement();
                if (vars != null && !vars.isEmpty()) {
                    built.resetProperties(vars);
                }
                return built;
            }

            @Override
            public AloftElementActions[] elementActions() {
                return resolvedActions.clone();
            }

            @Override
            public AloftElementListeners[] elementListeners() {
                return resolvedListeners.clone();
            }

            @Override
            public String valueUid() {
                return uid;
            }
        };
    }

    public AloftElement getRuntimeElement() { return runtimeElement; }
    public String getExtendsElementName() { return extendsElementName; }
    public String getTag() { return tag; }
    public String getThemeName() { return themeName; }
    public boolean isAcceptsChild() { return acceptsChild; }
    public Map<String, String> getStyles() { return Collections.unmodifiableMap(styles); }
    public Map<String, String> getAttributes() { return Collections.unmodifiableMap(attributes); }
    public List<String> getCssClasses() { return Collections.unmodifiableList(cssClasses); }
    public List<String> getSubclasses() { return Collections.unmodifiableList(subclasses); }
    public List<AloftElementActions> getActions() { return Collections.unmodifiableList(actions); }
    public List<AloftElementListeners> getListeners() { return Collections.unmodifiableList(listeners); }
    public AloftComponent getStructComponent() { return structComponent; }

    public List<AloftVariable> getDeclaredVariables() {
        ArrayList<AloftVariable> v = variables.get();
        return v == null ? Collections.emptyList() : Collections.unmodifiableList(v);
    }

    @Override
    public ArrayList<String> imports() {
        ArrayList<String> list = new ArrayList<>();
        list.add("io.extendedweb.aloft.lib._AloftElement");
        list.add("io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement");
        return list;
    }

    @Override
    public String extendsClassName() {
        return "_AloftElement";
    }

    @Override
    public String[] constructorArgs() {
        return new String[0];
    }

    public static String getMethod() {
        return "element";
    }

    public static Class<?> getContextClass() {
        return AloftParser.ElementContext.class;
    }

    public static Class<?> getObjectClass() {
        return _AloftElement.class;
    }

    private void parseStringMap(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName, Map<String, String> target) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property '" + propName + "' in element " + getName() + " must be an object literal.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = __.isset(entry.property_name()) ? entry.property_name().getText() : unquote(entry.string().getText());
            String val = requireScalar(entry.property_value(), new ContextContainer(entry, file), propName + "." + key);
            target.put(key, val);
        }
    }

    private static List<String> extractStringList(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        List<String> list = new ArrayList<>();
        if (__.isset(valCtx.array())) {
            for (AloftParser.Property_valueContext item : valCtx.array().property_value()) {
                list.add(requireScalar(item, errCtx, propName));
            }
            return list;
        }
        String single = requireScalar(valCtx, errCtx, propName);
        if (!single.isBlank()) {
            for (String token : single.trim().split("\\s+")) {
                if (!token.isBlank()) list.add(token);
            }
        }
        return list;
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

    private static boolean isHtmlAttributeProp(String prop) {
        return switch (prop) {
            case "href", "src", "alt", "placeholder", "type", "value", "name", "target", "rel", "role", "title" -> true;
            default -> false;
        };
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
}
