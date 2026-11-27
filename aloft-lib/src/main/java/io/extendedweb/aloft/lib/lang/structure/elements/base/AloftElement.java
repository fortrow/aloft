package io.extendedweb.aloft.lib.lang.structure.elements.base;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementImpl;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperty;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleClass;
import io.extendedweb.aloft.lib.ModuleElementAttributes;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.types.base.V;
import io.extendedweb.aloft.lib.lang.types.t.AloftComponentT;
import io.extendedweb.aloft.lib.lang.types.v.AloftComponentV;
import com.fortrow.jflux.todash.__;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

public abstract class AloftElement extends AloftComponent implements AloftElementImpl {

    protected String name = null;

//    protected ArrayList<AloftElement> children = new ArrayList<>();

    protected boolean acceptsIterator = false;
    protected AloftIterator iterator;

    protected boolean acceptsBuilder = false;
    protected boolean requiresBuilder = false;
    protected AloftBuilder builder = null;

    protected boolean isExtensible = false;
    protected ArrayList<AloftElementExtension> extensions = new ArrayList<>();
    protected HashMap<String, String> requiredElements = new HashMap<>();


    protected HashMap<String, ArrayList<String[]>> overrides = new HashMap<>();

    public AloftElement() {
        super();
    }

    public AloftElement(HashMap<String, Object> properties) {
        super(properties);
    }

    protected void init() {
        refresh();
    }

    protected abstract String name();
    protected abstract boolean acceptsIterator();
    protected abstract boolean acceptsBuilder();
    protected abstract boolean requiresBuilder();
    protected abstract boolean isExtensible();
    protected abstract boolean acceptsChild();
    protected abstract void setupProperties(AloftObjectProperties vars);

    protected String id() {
        return this.uniqueId;
    }

    protected void appendChild(AloftElement child) {
        if(acceptsChild()) addChild(child);
    }

    protected void applyStyle(String key, Class<?> c, HtmlElement element, AloftTheme theme) {
        if (theme != null && theme.getStyleModule() != null) {
            io.extendedweb.aloft.lib.ModuleElement modEl = theme.getStyleModule().get(c);
            if (modEl != null && modEl.fromKey(key) != null) {
                modEl.fromKey(key).apply(element, this.getModuleSubclasses());
            }
        }
        applyStyle(element, theme);
    }


    protected void applyStyle(HtmlElement element, AloftTheme theme) {
        if (theme == null) return;
        setClasses(theme.mergeByHash(getStyle().getHashes()), theme);
        for (int i = 0; i < classes.size(); i++) {
            element.addAttribute("class", classes.get(i).getTagClassName());
        }
    }


    public void applyOverrides() {
        try {
            for (String key : overrides.keySet()) {
                for (String[] arr : overrides.get(key)) {
                    String variable = null;
                    String property = arr[0];
                    if(property.contains(":")) {
                        String[] parts = property.split(":");
                        property = parts[0];
                        variable = parts[1];
                    }
                    String value = arr[1];
                    if (!__.isset(value)) value = var(variable);
                    if (!__.isset(value)) continue;
                    String[] psuedo = new String[arr.length - 2];
                    int x = 0;
                    for (int i = 2; i < arr.length; i++) {
                        psuedo[x] = arr[i];
                        x++;
                    }
                    if (psuedo.length == 0) addStyle(property, value, true);
                    else addStyle(property, value, psuedo, true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void setClasses(ArrayList<AloftStyleClass> classes, AloftTheme theme) {
        this.classes = classes;
            for(int i=0; i< children.size(); i++) {
                children.get(i).applyOverrides();
                children.get(i).setClasses(theme.mergeByHash(children.get(i).getStyle().getHashes()), theme);
            }

    }

    public void addSubclass(String subclass) {
        if (subclass != null && !subclass.isBlank()) {
            this.moduleSubclasses.add(subclass.trim());
        }
    }

    protected void applyVariantProps(String... propNames) {
        for (String propName : propNames) {
            Object val = var(propName);
            if (val == null) continue;
            String raw = String.valueOf(val).trim();
            if (raw.isEmpty()) continue;
            for (String token : raw.split("[\\s,]+")) {
                if (!token.isBlank()) {
                    addSubclass(token);
                }
            }
        }
    }

    protected void addChildPropIfPresent(HtmlElement target, String propName, AloftTheme theme, ElementMapper mapper) {
        if (target == null || vars == null) return;
        java.util.concurrent.atomic.AtomicReference<AloftObjectProperty> ref = vars.get(propName);
        if (ref == null || ref.get() == null || ref.get().value() == null) return;
        V val = ref.get().value();
        if (val instanceof AloftComponentV compV && compV.get() instanceof AloftComponent comp) {
            HtmlElement rendered = comp.html(theme, mapper);
            if (rendered != null) target.addChild(rendered);
        }
    }

    protected boolean flag(String propName) {
        Object val = var(propName);
        if (val == null) return false;
        if (val instanceof Boolean b) return b;
        return "true".equalsIgnoreCase(String.valueOf(val).trim());
    }

    protected void applyIdPropIfPresent(HtmlElement target) {
        Object idVal = var("id");
        if (idVal != null && !String.valueOf(idVal).isBlank()) {
            target.addAttribute("id", String.valueOf(idVal).trim(), true);
        }
    }

    protected void addAll(HtmlElement element, AloftTheme theme, ElementMapper mapper) {
        for (AloftComponent child : children) {
            element.addChild(child.html(theme, mapper));
        }
    }

    protected void addProperty(String variable, Object v) {

    }

    protected void addOverride(String variable, String property) {
        if(!overrides.containsKey("\34")) overrides.put("\34", new ArrayList<>());
        ArrayList<String[]> list = overrides.get("\34");
        list.add(new String[]{property + ":" + variable, null});
        overrides.replace("\34", list);
    }

    protected void addOverride(String[] subtypes, String variable, String property) {
        if(!overrides.containsKey("\34")) overrides.put("\34", new ArrayList<>());
        ArrayList<String[]> list = overrides.get("\34");
        list.add(new String[]{property + ":" + variable, null});
        overrides.replace("\34", list);
    }

    protected void addOverride(String[] subtypes, String variable, String property, String...events) {
        String key = "";
        for(int i=0; i<events.length; i++) key += ":" + events[i];
        if(!overrides.containsKey(key)) overrides.put(key, new ArrayList<>());
        ArrayList<String[]> list = overrides.get(key);
        String[] arr = new String[events.length + 2];
        arr[0] = property + ":" + variable;
        arr[1] = null;
        int x = 0;
        for(int i=2; i<arr.length; i++) { arr[i] = events[x]; x++; }
        list.add(arr);
        overrides.replace(key, list);
    }

    protected void addOverride(String variable, String property, String...events) {
        String key = "";
        for(int i=0; i<events.length; i++) key += ":" + events[i];
        if(!overrides.containsKey(key)) overrides.put(key, new ArrayList<>());
        ArrayList<String[]> list = overrides.get(key);
        String[] arr = new String[events.length + 2];
        arr[0] = property + ":" + variable;
        arr[1] = null;
        int x = 0;
        for(int i=2; i<arr.length; i++) { arr[i] = events[x]; x++; }
        list.add(arr);
        overrides.replace(key, list);
    }

    protected void addFlaggedOverride(String flag, String property, String value, String...events) {
        Object flagVal = var(flag);
        if (!(flagVal instanceof Boolean b) || !b) return;
        String key = "";
        for(int i=0; i<events.length; i++) key += ":" + events[i];
        if(!overrides.containsKey(flag)) overrides.put(flag, new ArrayList<>());
        ArrayList<String[]> list = overrides.get(flag);
        String[] arr = new String[events.length + 2];
        arr[0] = property;
        arr[1] = value;
        int x = 0;
        for(int i=2; i<arr.length; i++) { arr[i] = events[x]; x++; }
        list.add(arr);
        overrides.replace(flag, list);
    }

    protected void addFlaggedOverride(String flag, String property, String value) {
        Object flagVal = var(flag);
        if (!(flagVal instanceof Boolean b) || !b) return;
        if(!overrides.containsKey("\34")) overrides.put("\34", new ArrayList<>());
        ArrayList<String[]> list = overrides.get("\34");
        list.add(new String[]{property, value});
        overrides.replace("\34", list);
    }

    protected void addFlaggedOverride(String[] subtypes, String flag, String property, String value, String...events) {
        Object flagVal = var(flag);
        if (!(flagVal instanceof Boolean b) || !b) return;
        String key = "";
        for(int i=0; i<events.length; i++) key += ":" + events[i];
        if(!overrides.containsKey(flag)) overrides.put(flag, new ArrayList<>());
        ArrayList<String[]> list = overrides.get(flag);
        String[] arr = new String[events.length + 2];
        arr[0] = property;
        arr[1] = value;
        int x = 0;
        for(int i=2; i<arr.length; i++) { arr[i] = events[x]; x++; }
        list.add(arr);
        overrides.replace(flag, list);
    }

    protected void addFlaggedOverride(String[] subtypes, String flag, String property, String value) {
        Object flagVal = var(flag);
        if (!(flagVal instanceof Boolean b) || !b) return;
        if(!overrides.containsKey("\34")) overrides.put("\34", new ArrayList<>());
        ArrayList<String[]> list = overrides.get("\34");
        list.add(new String[]{property, value});
        overrides.replace("\34", list);
    }

    public void addSubclasses(String...classes) {
        this.moduleSubclasses.addAll(Arrays.asList(classes));
    }

    private void setupExtensions() {
        this.isExtensible = isExtensible();
    }

    public void setupExtensions(AloftElementExtension... extensions) {
        this.isExtensible = isExtensible();
        if(this.isExtensible) this.extensions = new ArrayList<>(Arrays.asList(extensions));
    }

    private void setupIterator() {
        this.acceptsIterator = acceptsIterator();
    }

    protected void setupIterator(AloftIterator iterator) {
        this.acceptsIterator = acceptsIterator();
        if(this.acceptsIterator) this.iterator = iterator;
    }
    protected void setupBuilder() {
        this.requiresBuilder = requiresBuilder();
        this.acceptsBuilder = this.requiresBuilder || acceptsBuilder();
    }

    protected void setupBuilder(AloftBuilder builder) {
        this.requiresBuilder = requiresBuilder();
        this.acceptsBuilder = this.requiresBuilder || acceptsBuilder();
        if(this.requiresBuilder || this.acceptsBuilder) {
            registerBuilder(builder);
            this.builder = builder;
        }
    }

    protected void requiredElements(HashMap<String, String> requirements) {  }

    @Override
    public HtmlElement html(AloftTheme theme, ElementMapper mapper) {
        if(__.isset(mapper)) mapper.addElementExtensions(this);
        HtmlElement el = create(theme, mapper);
        applyUniversalReactiveAttributes(el);
        return el;
    }

    /**
     * Automatically wires universal reactive attributes ({@code show}/{@code visibleIf},
     * {@code repeat}/{@code forEach} + {@code as}, {@code bind}, {@code staticBind}, and
     * {@code ${...}} template interpolation) onto any Aloft element's rendered HTML.
     */
    protected void applyUniversalReactiveAttributes(HtmlElement el) {
        if (el == null || vars == null) return;
        Object showExpr = var("show");
        if (showExpr == null) showExpr = var("visibleIf");
        if (showExpr != null && !String.valueOf(showExpr).isBlank()) {
            el.addAttribute("data-aloft-if", String.valueOf(showExpr).trim(), true);
        }
        Object repeatExpr = var("repeat");
        if (repeatExpr == null) repeatExpr = var("forEach");
        if (repeatExpr != null && !String.valueOf(repeatExpr).isBlank()) {
            el.addAttribute("data-aloft-repeat", String.valueOf(repeatExpr).trim(), true);
            Object asVal = var("as");
            el.addAttribute("data-aloft-as", (asVal != null && !String.valueOf(asVal).isBlank()) ? String.valueOf(asVal).trim() : "item", true);
        }
        Object staticBind = var("staticBind");
        if (staticBind != null && !String.valueOf(staticBind).isBlank()) {
            el.addAttribute("data-aloft-static", String.valueOf(staticBind).trim().replace("::", "."), true);
        }
        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank() && !el.hasAttribute("data-aloft-bind")) {
            el.addAttribute("data-aloft-bind", String.valueOf(bindVal).trim().replace("::", "."), true);
        }
        Object textVal = var("text");
        if (textVal != null) {
            String rawText = String.valueOf(textVal);
            if (rawText.contains("${") && rawText.contains("}")) {
                el.addAttribute("data-aloft-interp", rawText, true);
                String trimmed = rawText.trim();
                if (trimmed.startsWith("${") && trimmed.endsWith("}") && trimmed.indexOf("${", 2) < 0) {
                    String key = trimmed.substring(2, trimmed.length() - 1).trim().replace("::", ".");
                    if (key.contains(".") && !el.hasAttribute("data-aloft-static")) {
                        el.addAttribute("data-aloft-static", key, true);
                    }
                }
            }
        }
    }

    protected void registerBuilder(AloftBuilder builder) { }

    protected <Any> Any var(String key) {
        if (vars == null) return null;
        AloftObjectProperty property = vars.get(getName(), key);
        if (!__.isset(property) || !__.isset(property.value())) return null;
        V raw = property.value();
        if (raw instanceof io.extendedweb.aloft.lib.lang.types.v.NullV
                || raw instanceof io.extendedweb.aloft.lib.lang.types.v.UndefinedV) {
            return null;
        }
        Object unpacked = raw.get();
        while (unpacked instanceof V inner) {
            if (inner instanceof io.extendedweb.aloft.lib.lang.types.v.NullV
                    || inner instanceof io.extendedweb.aloft.lib.lang.types.v.UndefinedV) {
                return null;
            }
            unpacked = inner.get();
        }
        return (Any) unpacked;
    }

    protected <Any> Any child() {
        if (getProperties() == null) return null;
        java.util.concurrent.atomic.AtomicReference<AloftObjectProperty> ref = vars != null ? vars.get("child") : null;
        if (ref == null || ref.get() == null) return null;
        return (Any) ref.get().value();
    }

    public void builder(String key, String[]...vars) {
        builder.add(key, vars);
        build();
    }

    protected void build() {
        for(int i=0; i< builder.size(); i++) addChild(builder.get(i));
    }

    public void refresh() {
        setupExtensions();
        if (this.isExtensible) requiredElements(this.requiredElements);
        setupProperties(this.vars);
        setupBuilder();
        if (this.requiresBuilder || this.acceptsBuilder) setupBuilder(new AloftBuilder());
        setupIterator();
        if (this.requiresBuilder || this.acceptsBuilder) build();
    }

    @Override
    public String getName() {
        return name();
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[0];
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[0];
    }

    @Override
    public String valueUid() {
        return this.uniqueId;
    }

}
